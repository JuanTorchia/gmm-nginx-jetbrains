package net.gmmhub.nginx

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopupFactory

internal object NginxLinks {
    const val REPOSITORY = "https://github.com/JuanTorchia/gmm-nginx-jetbrains"
    const val NEW_ISSUE = "$REPOSITORY/issues/new/choose"
    const val DISCUSSIONS = "$REPOSITORY/discussions"
    const val REVIEWS = "https://plugins.jetbrains.com/plugin/37051-nginx-config-gmm-/reviews"
}

/** Help menu entry: star the repository, report an issue or ask a question, each opened in the browser. */
class NginxStarOrReportAction : DumbAwareAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        JBPopupFactory.getInstance()
            .createPopupChooserBuilder(CHOICES.keys.toList())
            .setTitle("NGINX Config (GMM)")
            .setItemChosenCallback { BrowserUtil.browse(CHOICES.getValue(it)) }
            .createPopup()
            .showInBestPositionFor(e.dataContext)
    }

    internal companion object {
        val CHOICES = linkedMapOf(
            "Star on GitHub" to NginxLinks.REPOSITORY,
            "Report an Issue" to NginxLinks.NEW_ISSUE,
            "Ask a Question (GitHub Discussions)" to NginxLinks.DISCUSSIONS,
        )
    }
}
