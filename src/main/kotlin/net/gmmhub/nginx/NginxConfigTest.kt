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
import java.io.File
import java.nio.file.Path

/** Runs `nginx -t -c <config>` with a local nginx binary and reports the result as a notification. */
internal object NginxConfigTest {
    private const val TIMEOUT_MS = 30_000

    // nginx: [emerg] unknown directive "foo" in /etc/nginx/conf.d/app.conf:12
    private val ERROR_LOCATION = Regex("""\[(?:emerg|alert|crit|error)] .* in (.+):(\d+)\s*$""", RegexOption.MULTILINE)

    data class Location(val path: String, val line: Int)

    fun commandLine(nginx: File, config: Path): GeneralCommandLine =
        GeneralCommandLine(nginx.path, "-t", "-c", config.toString()).withWorkingDirectory(config.parent)

    /** The first file and line nginx blamed, if any. */
    fun errorLocation(output: String): Location? =
        ERROR_LOCATION.find(output)?.let { Location(it.groupValues[1], it.groupValues[2].toInt()) }

    /** The current file when nginx can load it on its own, otherwise the project's `nginx.conf`. */
    fun findMainConfig(project: Project, current: VirtualFile?): VirtualFile? = ReadAction.compute<VirtualFile?, RuntimeException> {
        current?.takeIf { NginxFiles.isNginxConfig(it) && NginxDetection.isMainConfig(String(it.contentsToByteArray(), it.charset)) }
            ?: FilenameIndex.getVirtualFilesByName("nginx.conf", GlobalSearchScope.projectScope(project))
                .minByOrNull { it.path.length }
    }

    fun run(project: Project, current: VirtualFile?) {
        val nginx = when (val lookup = NginxExecutables.resolve("nginx", NginxSettings.getInstance().nginxPath)) {
            is ExecutableLookup.Found -> lookup.executable
            is ExecutableLookup.ConfiguredPathInvalid ->
                return notifyMissingNginx(project, "The configured nginx executable <code>${lookup.path}</code> does not exist or is not executable.")
            ExecutableLookup.NotOnPath ->
                return notifyMissingNginx(project, "nginx was not found on PATH. Install nginx or set its path in the NGINX settings.")
        }
        object : Task.Backgroundable(project, "Testing nginx configuration", true) {
            override fun run(indicator: ProgressIndicator) {
                val config = findMainConfig(project, current)
                if (config == null) {
                    notify(
                        project,
                        "No nginx configuration to test",
                        "Open a config with a top-level <code>events</code> or <code>http</code> block, or add an <code>nginx.conf</code> to the project.",
                        NotificationType.WARNING,
                    )
                    return
                }
                val result = CapturingProcessHandler(commandLine(nginx, config.toNioPath())).runProcessWithProgressIndicator(indicator, TIMEOUT_MS)
                val output = (result.stdout + result.stderr).trim()
                val passed = result.exitCode == 0 && !result.isTimeout
                val title = if (passed) "nginx -t: ${config.name} is valid" else "nginx -t: ${config.name} has errors"
                val notification = NginxNotifications.group().createNotification(
                    title,
                    "<pre>${StringUtil.escapeXmlEntities(output.ifEmpty { "(no output)" })}</pre>",
                    if (passed) NotificationType.INFORMATION else NotificationType.ERROR,
                )
                errorLocation(output)?.let { location ->
                    notification.addAction(NotificationAction.createSimple("Go to ${File(location.path).name}:${location.line}") {
                        LocalFileSystem.getInstance().refreshAndFindFileByPath(location.path)?.let {
                            OpenFileDescriptor(project, it, location.line - 1, 0).navigate(true)
                        }
                    })
                }
                notification.notify(project)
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
