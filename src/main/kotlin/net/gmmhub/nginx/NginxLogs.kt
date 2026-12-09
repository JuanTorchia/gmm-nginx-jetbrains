package net.gmmhub.nginx

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.ui.ConsoleView
import com.intellij.execution.ui.ConsoleViewContentType
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.util.concurrency.AppExecutorUtil
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/** A log the user can follow: a file on this machine, or the output of a running container. */
internal sealed interface NginxLogSource {
    val title: String

    data class LogFile(val file: File) : NginxLogSource {
        override val title: String get() = file.name
    }

    data class Container(val name: String) : NginxLogSource {
        override val title: String get() = "docker: $name"
    }
}

internal object NginxLogs {
    const val TOOL_WINDOW_ID = "NGINX Logs"
    private const val INITIAL_BYTES = 64 * 1024L
    private const val POLL_MS = 500L

    // error_log /var/log/nginx/error.log warn;   access_log logs/access.log main;
    private val LOG_DIRECTIVE = Regex("""^\s*(?:error_log|access_log)\s+("[^"]+"|'[^']+'|[^\s;]+)""", RegexOption.MULTILINE)

    /** Paths of `error_log` / `access_log` in a config, without `off`, `syslog:`, `stderr` or `memory:` targets. */
    fun logPaths(text: CharSequence): List<String> =
        LOG_DIRECTIVE.findAll(text).map { it.groupValues[1].trim('"', '\'') }
            .filterNot { it == "off" || it == "stderr" || it.startsWith("syslog:") || it.startsWith("memory:") || '$' in it }
            .distinct()
            .toList()

    /** Log files the project's nginx configs write to and that exist on this machine. */
    fun configuredLogFiles(project: Project): List<File> = ReadAction.computeBlocking<List<File>, RuntimeException> {
        val files = mutableListOf<File>()
        ProjectFileIndex.getInstance(project).iterateContent { file ->
            if (!file.isDirectory && NginxFiles.isNginxConfig(file)) {
                val text = String(file.contentsToByteArray(), file.charset)
                for (path in logPaths(text)) {
                    val candidate = File(path).takeIf { it.isAbsolute } ?: File(file.parent.path, path)
                    if (candidate.isFile) files += candidate.canonicalFile
                }
            }
            true
        }
        files.distinct()
    }

    /** Lets the user pick a log and opens it in the NGINX Logs tool window. */
    fun choose(project: Project, event: AnActionEvent) {
        val sources = configuredLogFiles(project).map { NginxLogSource.LogFile(it) } +
            listOfNotNull(NginxSettings.getInstance().dockerContainer.takeIf { it.isNotEmpty() }?.let { NginxLogSource.Container(it) })
        val choices = sources.map { it.title to { open(project, it) } } + ("Choose a log file…" to { chooseFile(project) })
        JBPopupFactory.getInstance()
            .createPopupChooserBuilder(choices.map { it.first })
            .setTitle("Follow nginx Log")
            .setItemChosenCallback { title -> choices.first { it.first == title }.second() }
            .createPopup()
            .showInBestPositionFor(event.dataContext)
    }

    private fun chooseFile(project: Project) {
        val descriptor = FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor().withTitle("Select an nginx Log File")
        FileChooser.chooseFile(descriptor, project, null) { open(project, NginxLogSource.LogFile(it.toNioPath().toFile())) }
    }

    fun open(project: Project, source: NginxLogSource) {
        val manager = ToolWindowManager.getInstance(project)
        val toolWindow = manager.getToolWindow(TOOL_WINDOW_ID) ?: return
        toolWindow.isAvailable = true
        val console = TextConsoleBuilderFactory.getInstance().createBuilder(project).apply { setViewer(true) }.console
        val content = toolWindow.contentManager.factory.createContent(console.component, source.title, false)
        content.setDisposer(console)
        toolWindow.contentManager.addContent(content)
        toolWindow.contentManager.setSelectedContent(content)
        toolWindow.activate(null)
        when (source) {
            is NginxLogSource.LogFile -> follow(source.file, console)
            is NginxLogSource.Container -> followContainer(source.name, console)
        }
    }

    /** Prints the end of the file, then whatever is appended; starts over when the file is rotated. */
    private fun follow(file: File, console: ConsoleView) {
        var position = (file.length() - INITIAL_BYTES).coerceAtLeast(0)
        val task = AppExecutorUtil.getAppScheduledExecutorService().scheduleWithFixedDelay({
            val length = file.length()
            if (length < position) position = 0
            if (length > position) {
                RandomAccessFile(file, "r").use { input ->
                    input.seek(position)
                    val bytes = ByteArray((length - position).toInt())
                    input.readFully(bytes)
                    position = length
                    console.print(String(bytes, StandardCharsets.UTF_8), ConsoleViewContentType.NORMAL_OUTPUT)
                }
            }
        }, 0, POLL_MS, TimeUnit.MILLISECONDS)
        Disposer.register(console, Disposable { task.cancel(false) })
    }

    private fun followContainer(container: String, console: ConsoleView) {
        val docker = (NginxExecutables.resolve("docker", "") as? ExecutableLookup.Found)?.executable
        if (docker == null) {
            console.print("docker was not found on PATH.\n", ConsoleViewContentType.ERROR_OUTPUT)
            return
        }
        val handler = OSProcessHandler(GeneralCommandLine(docker.path, "logs", "--follow", "--tail", "200", container))
        console.attachToProcess(handler)
        handler.startNotify()
        Disposer.register(console, Disposable { handler.destroyProcess() })
    }
}

/** The NGINX Logs tool window stays hidden until a log is followed; its tabs are added by [NginxLogs.open]. */
class NginxLogsToolWindowFactory : ToolWindowFactory {
    override fun shouldBeAvailable(project: Project): Boolean = false

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) = Unit
}
