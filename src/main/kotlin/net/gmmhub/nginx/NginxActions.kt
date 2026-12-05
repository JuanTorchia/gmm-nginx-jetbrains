package net.gmmhub.nginx

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAwareAction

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
