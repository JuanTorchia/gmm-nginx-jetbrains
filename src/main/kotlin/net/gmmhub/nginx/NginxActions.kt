package net.gmmhub.nginx

import com.google.gson.JsonObject
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.notification.NotificationType
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.platform.lsp.api.LspClient
import com.intellij.platform.lsp.api.LspClientManager
import com.intellij.platform.lsp.api.LspServerState
import com.intellij.testFramework.LightVirtualFile
import org.eclipse.lsp4j.ExecuteCommandParams
import net.gmmhub.nginx.rating.RatingPrompt
import javax.swing.SwingConstants

abstract class NginxProjectAction : DumbAwareAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project != null
    }
}

class NginxRestartServerAction : NginxProjectAction() {
    override fun actionPerformed(e: AnActionEvent) {
        NginxLspIntegrationProvider.restart(e.project ?: return)
    }
}

/** Runs `nginx -t` on the current file when nginx can load it on its own, otherwise on the project's nginx.conf. */
class NginxTestConfigurationAction : NginxProjectAction() {
    override fun update(e: AnActionEvent) {
        super.update(e)
        if (e.isFromContextMenu) {
            val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
            e.presentation.isEnabledAndVisible = e.project != null && file != null && NginxFiles.isNginxConfig(file)
        }
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        FileDocumentManager.getInstance().saveAllDocuments()
        NginxConfigTest.run(project, e.getData(CommonDataKeys.VIRTUAL_FILE))
    }
}

/** Follows an nginx log file or a container's output in the NGINX Logs tool window. */
class NginxFollowLogAction : NginxProjectAction() {
    override fun actionPerformed(e: AnActionEvent) {
        NginxLogs.choose(e.project ?: return, e)
    }
}

abstract class NginxConvertAction(
    private val command: String,
    private val outputName: String,
) : NginxProjectAction() {
    override fun update(e: AnActionEvent) {
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
        e.presentation.isEnabledAndVisible = e.project != null && file != null && NginxFiles.isNginxConfig(file)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val client = runningClient(project)
        if (client == null) {
            conversionError(project, "The NGINX language server is still starting. Try the conversion again in a moment.")
            return
        }
        val position = editor.caretModel.logicalPosition
        val argument = mapOf(
            "uri" to file.url,
            "position" to mapOf("line" to position.line, "character" to position.column),
        )
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                val response = client.sendRequestSync {
                    it.workspaceService.executeCommand(ExecuteCommandParams(command, listOf(argument)))
                }
                val result = NginxConversion.parse(response)
                    ?: throw IllegalStateException("The language server returned an invalid conversion result.")
                ApplicationManager.getApplication().invokeLater {
                    val virtualFile = LightVirtualFile(outputName, result.content)
                    val manager = FileEditorManagerEx.getInstanceEx(project)
                    manager.currentWindow?.let { manager.createSplitter(SwingConstants.VERTICAL, it) }
                    manager.openFile(virtualFile, true, true)
                    RatingPrompt.getInstance().onSuccessfulUse(project)
                }
            } catch (error: Exception) {
                ApplicationManager.getApplication().invokeLater {
                    conversionError(project, error.cause?.message ?: error.message ?: "The conversion failed.")
                }
            }
        }
    }
}

/** Lists the workspace's ingress-nginx annotations with their Gateway API, Traefik and HAProxy equivalents. */
class NginxIngressMigrationReportAction : NginxProjectAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        FileDocumentManager.getInstance().saveAllDocuments()
        val client = runningClient(project)
        if (client == null) {
            reportError(
                project,
                "Open an nginx configuration or an ingress-nginx manifest so the NGINX language server starts, then run the report again.",
            )
            return
        }
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                val report = client.sendRequestSync { (it as NginxLanguageServer).ingressMigrationReport() }
                    ?: throw IllegalStateException("The language server did not answer.")
                ApplicationManager.getApplication().invokeLater {
                    FileEditorManagerEx.getInstanceEx(project).openFile(LightVirtualFile(REPORT_NAME, report), true, true)
                    RatingPrompt.getInstance().onSuccessfulUse(project)
                }
            } catch (error: Exception) {
                ApplicationManager.getApplication().invokeLater {
                    reportError(project, error.cause?.message ?: error.message ?: "The report failed.")
                }
            }
        }
    }

    private fun reportError(project: Project, message: String) {
        NginxNotifications.group()
            .createNotification("ingress-nginx migration report failed", message, NotificationType.ERROR)
            .notify(project)
    }

    private companion object {
        const val REPORT_NAME = "ingress-nginx-migration-report.md"
    }
}

class NginxConvertToCaddyAction : NginxConvertAction("nginx.convertServerToCaddy", "Caddyfile")

class NginxConvertToTraefikAction : NginxConvertAction("nginx.convertServerToTraefik", "nginx-traefik.yaml")

internal data class NginxConversionResult(val content: String, val title: String)

internal object NginxConversion {
    fun parse(response: Any?): NginxConversionResult? {
        val json = response as? JsonObject ?: return null
        val content = json.get("content")?.takeIf { it.isJsonPrimitive }?.asString ?: return null
        val title = json.get("title")?.takeIf { it.isJsonPrimitive }?.asString ?: "Converted proxy config"
        return NginxConversionResult(content, title)
    }
}

private fun runningClient(project: Project): LspClient? =
    LspClientManager.getInstance(project)
        .getClients(NginxLspIntegrationProvider::class.java)
        .firstOrNull { it.state == LspServerState.Running }

private fun conversionError(project: Project, message: String) {
    NginxNotifications.group()
        .createNotification("NGINX conversion failed", message, NotificationType.ERROR)
        .notify(project)
}
