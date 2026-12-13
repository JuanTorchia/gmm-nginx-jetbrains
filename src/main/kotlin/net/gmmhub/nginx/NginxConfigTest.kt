package net.gmmhub.nginx

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import net.gmmhub.nginx.rating.RatingPrompt
import java.io.File
import java.nio.file.Path

/**
 * Runs `nginx -t` with a local nginx, a Docker image that gets the config mounted read-only, or inside a
 * running container, and reports the result as a notification with a link to the line nginx blames.
 */
internal object NginxConfigTest {
    private const val TIMEOUT_MS = 30_000

    // nginx: [emerg] unknown directive "foo" in /etc/nginx/conf.d/app.conf:12
    private val ERROR_LOCATION = Regex("""\[(?:emerg|alert|crit|error)] .* in (.+):(\d+)\s*$""", RegexOption.MULTILINE)

    data class Location(val path: String, val line: Int)

    /** In-container path the Docker image runner mounts the config directory at. */
    const val CONTAINER_PREFIX = "/etc/nginx"

    /** The command to run, and how to turn a path nginx prints into a local one. */
    data class TestCommand(val commandLine: GeneralCommandLine, val localPath: (String) -> String?)

    fun commandLine(nginx: File, config: Path): GeneralCommandLine =
        GeneralCommandLine(nginx.path, "-t", "-c", config.toString()).withWorkingDirectory(config.parent)

    /** `docker run --rm --network none -v <dir>:/etc/nginx:ro <image> nginx -t -c /etc/nginx/<file>`. */
    fun dockerImageCommand(docker: File, image: String, config: Path): TestCommand {
        val directory = config.parent
        val commandLine = GeneralCommandLine(
            docker.path, "run", "--rm", "--network", "none",
            "-v", "$directory:$CONTAINER_PREFIX:ro",
            image, "nginx", "-t", "-c", "$CONTAINER_PREFIX/${config.fileName}",
        )
        return TestCommand(commandLine) { mapContainerPath(it, directory) }
    }

    /** `docker exec <container> nginx -t`: tests the container's own config, mapped to the project when it mirrors /etc/nginx. */
    fun dockerContainerCommand(docker: File, container: String, localConfigDirectory: Path?): TestCommand =
        TestCommand(GeneralCommandLine(docker.path, "exec", container, "nginx", "-t")) { path ->
            localConfigDirectory?.let { mapContainerPath(path, it) }
        }

    fun mapContainerPath(path: String, directory: Path): String? {
        if (path != CONTAINER_PREFIX && !path.startsWith("$CONTAINER_PREFIX/")) return path.takeIf { File(it).isFile }
        return directory.resolve(path.removePrefix(CONTAINER_PREFIX).trimStart('/')).toString()
    }

    /** The first file and line nginx blamed, if any. */
    fun errorLocation(output: String): Location? =
        ERROR_LOCATION.find(output)?.let { Location(it.groupValues[1], it.groupValues[2].toInt()) }

    /** The current file when nginx can load it on its own, otherwise the project's `nginx.conf`. */
    fun findMainConfig(project: Project, current: VirtualFile?): VirtualFile? = ReadAction.computeBlocking<VirtualFile?, RuntimeException> {
        current?.takeIf { NginxFiles.isNginxConfig(it) && NginxDetection.isMainConfig(String(it.contentsToByteArray(), it.charset)) }
            ?: FilenameIndex.getVirtualFilesByName("nginx.conf", GlobalSearchScope.projectScope(project))
                .minByOrNull { it.path.length }
    }

    fun run(project: Project, current: VirtualFile?) {
        val settings = NginxSettings.getInstance()
        val runner = settings.testRunner
        val executable = if (runner == NginxSettings.TEST_RUNNER_LOCAL) "nginx" else "docker"
        val configured = if (runner == NginxSettings.TEST_RUNNER_LOCAL) settings.nginxPath else ""
        val binary = when (val lookup = NginxExecutables.resolve(executable, configured)) {
            is ExecutableLookup.Found -> lookup.executable
            is ExecutableLookup.ConfiguredPathInvalid ->
                return notifyMissingNginx(project, "The configured nginx executable <code>${lookup.path}</code> does not exist or is not executable.")
            ExecutableLookup.NotOnPath ->
                return notifyMissingNginx(project, "<code>$executable</code> was not found on PATH. Install it or choose another way to run nginx -t in the NGINX settings.")
        }
        if (runner == NginxSettings.TEST_RUNNER_DOCKER_CONTAINER && settings.dockerContainer.isEmpty()) {
            return notifyMissingNginx(project, "Set the name of the running container in the NGINX settings.")
        }
        object : Task.Backgroundable(project, "Testing nginx configuration", true) {
            override fun run(indicator: ProgressIndicator) {
                val config = findMainConfig(project, current)
                if (config == null && runner != NginxSettings.TEST_RUNNER_DOCKER_CONTAINER) {
                    notify(
                        project,
                        "No nginx configuration to test",
                        "Open a config with a top-level <code>events</code> or <code>http</code> block, or add an <code>nginx.conf</code> to the project.",
                        NotificationType.WARNING,
                    )
                    return
                }
                val command = when (runner) {
                    NginxSettings.TEST_RUNNER_DOCKER_IMAGE -> dockerImageCommand(binary, settings.dockerImage, config!!.toNioPath())
                    NginxSettings.TEST_RUNNER_DOCKER_CONTAINER -> dockerContainerCommand(binary, settings.dockerContainer, config?.toNioPath()?.parent)
                    else -> TestCommand(commandLine(binary, config!!.toNioPath())) { it }
                }
                val result = CapturingProcessHandler(command.commandLine).runProcessWithProgressIndicator(indicator, TIMEOUT_MS)
                val output = (result.stdout + result.stderr).trim()
                val passed = result.exitCode == 0 && !result.isTimeout
                val subject = if (runner == NginxSettings.TEST_RUNNER_DOCKER_CONTAINER) settings.dockerContainer else config!!.name
                val title = if (passed) "nginx -t: $subject is valid" else "nginx -t: $subject has errors"
                val notification = NginxNotifications.group().createNotification(
                    title,
                    "<pre>${StringUtil.escapeXmlEntities(output.ifEmpty { "(no output)" })}</pre>",
                    if (passed) NotificationType.INFORMATION else NotificationType.ERROR,
                )
                errorLocation(output)?.let { location ->
                    val local = command.localPath(location.path) ?: return@let
                    notification.addAction(NotificationAction.createSimple("Go to ${File(local).name}:${location.line}") {
                        LocalFileSystem.getInstance().refreshAndFindFileByPath(local)?.let {
                            OpenFileDescriptor(project, it, location.line - 1, 0).navigate(true)
                        }
                    })
                }
                notification.notify(project)
                if (passed) RatingPrompt.getInstance().onSuccessfulUse(project)
            }
        }.queue()
    }

    private fun notifyMissingNginx(project: Project, reason: String) {
        NginxNotifications.group()
            .createNotification("Cannot run nginx -t", reason, NotificationType.WARNING)
            .addAction(NotificationAction.createSimpleExpiring("Configure nginx…") {
                ShowSettingsUtil.getInstance().showSettingsDialog(project, NginxConfigurable::class.java)
            })
            .notify(project)
    }

    private fun notify(project: Project, title: String, content: String, type: NotificationType) =
        NginxNotifications.group().createNotification(title, content, type).notify(project)
}
