package net.gmmhub.nginx

import com.google.gson.JsonPrimitive
import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.ide.BrowserUtil
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.extensions.PluginAware
import com.intellij.openapi.extensions.PluginDescriptor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspClientManager
import com.intellij.platform.lsp.api.LspIntegrationProvider
import com.intellij.platform.lsp.api.LspClient
import com.intellij.platform.lsp.api.ProjectWideLspClientDescriptor
import com.intellij.platform.lsp.api.customization.LspCodeLensCustomizer
import com.intellij.platform.lsp.api.customization.LspCodeLensSupport
import com.intellij.platform.lsp.api.customization.LspCommandsCustomizer
import com.intellij.platform.lsp.api.customization.LspCommandsSupport
import com.intellij.platform.lsp.api.customization.LspCustomization
import com.intellij.platform.lsp.api.customization.LspDiagnosticsCustomizer
import com.intellij.platform.lsp.api.customization.LspDiagnosticsSupport
import com.intellij.platform.lsp.api.customization.LspFormattingCustomizer
import com.intellij.platform.lsp.api.customization.LspFormattingSupport
import net.gmmhub.nginx.rating.RatingPrompt
import org.eclipse.lsp4j.CodeLens
import org.eclipse.lsp4j.Command
import org.eclipse.lsp4j.ConfigurationItem
import org.eclipse.lsp4j.Diagnostic
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest
import org.eclipse.lsp4j.services.LanguageServer
import java.awt.event.MouseEvent
import java.io.File
import java.nio.file.Path
import java.util.concurrent.CompletableFuture

class NginxLspIntegrationProvider : LspIntegrationProvider, PluginAware {
    private lateinit var plugin: PluginDescriptor

    override fun setPluginDescriptor(pluginDescriptor: PluginDescriptor) {
        plugin = pluginDescriptor
    }

    override fun fileOpened(
        project: Project,
        file: VirtualFile,
        clientStarter: LspIntegrationProvider.LspClientStarter,
    ) {
        if (!NginxFiles.isLanguageServerFile(file)) return
        when (val node = NginxExecutables.resolve("node", NginxSettings.getInstance().nodePath)) {
            is ExecutableLookup.Found -> {
                val serverScript = NginxPlugin.serverScript(plugin.pluginPath)
                clientStarter.ensureClientStarted(NginxLspClientDescriptor(project, node.executable, serverScript))
            }
            is ExecutableLookup.ConfiguredPathInvalid -> notifyNodeUnavailable(
                project,
                "The configured Node.js executable <code>${node.path}</code> does not exist or is not executable.",
            )
            ExecutableLookup.NotOnPath -> notifyNodeUnavailable(
                project,
                "Node.js was not found on PATH. Install Node.js (LTS) or set its path in the NGINX settings.",
            )
        }
    }

    private fun notifyNodeUnavailable(project: Project, reason: String) {
        if (project.getUserData(NODE_WARNING_SHOWN) == true) return
        project.putUserData(NODE_WARNING_SHOWN, true)
        NginxNotifications.group()
            .createNotification(
                "NGINX language server unavailable",
                "$reason Validation, completion, hover, and navigation need it. Syntax highlighting still works.",
                NotificationType.WARNING,
            )
            .addAction(NotificationAction.createSimpleExpiring("Configure Node.js…") {
                ShowSettingsUtil.getInstance().showSettingsDialog(project, NginxConfigurable::class.java)
            })
            .notify(project)
    }

    companion object {
        private val NODE_WARNING_SHOWN = Key.create<Boolean>("nginx.node.warning.shown")

        /** Lets a settings change report a still-missing Node.js again. */
        fun resetNodeWarnings() {
            ProjectManager.getInstance().openProjects.forEach { it.putUserData(NODE_WARNING_SHOWN, null) }
        }

        /** Restarts the server so it reads the settings again; files still open start it if it was not running. */
        fun restart(project: Project) {
            project.putUserData(NODE_WARNING_SHOWN, null)
            LspClientManager.getInstance(project).stopAndRestartClientsIfNeeded(NginxLspIntegrationProvider::class.java)
        }
    }
}

internal object NginxNotifications {
    fun group() = NotificationGroupManager.getInstance().getNotificationGroup("NGINX Config (GMM)")
}

/** Requests the bundled server handles beyond the LSP specification. */
interface NginxLanguageServer : LanguageServer {
    /** Markdown report of the workspace's ingress-nginx annotations and their migration targets. */
    @JsonRequest("nginx/ingressMigrationReport")
    fun ingressMigrationReport(): CompletableFuture<String>
}

private class NginxLspClientDescriptor(
    project: Project,
    private val node: File,
    private val serverScript: Path,
) : ProjectWideLspClientDescriptor(project, "NGINX") {

    override fun isSupportedFile(file: VirtualFile): Boolean = NginxFiles.isLanguageServerFile(file)

    override fun createCommandLine(): GeneralCommandLine =
        GeneralCommandLine(node.path, serverScript.toString(), "--stdio")

    override val lsp4jServerClass: Class<out LanguageServer> = NginxLanguageServer::class.java

    override fun getLanguageId(file: VirtualFile): String = if (NginxFiles.isIngressNginxYaml(file)) "yaml" else "nginx"

    override fun getWorkspaceConfiguration(item: ConfigurationItem): Any? =
        if (item.section == "nginx") {
            NginxProjectSettings.getInstance(project).asLspConfiguration(NginxCertView.isInstalled())
        } else {
            null
        }

    override val lspCustomization: LspCustomization = object : LspCustomization() {
        // The default only formats through the server when it registers formatting dynamically and the IDE
        // has no formatter; this server declares it statically and TextMate files have the plain-text one.
        override val formattingCustomizer: LspFormattingCustomizer = object : LspFormattingSupport() {
            override fun shouldFormatThisFileExclusivelyByServer(
                file: VirtualFile,
                ideCanFormatThisFileItself: Boolean,
                serverExplicitlyWantsToFormatThisFile: Boolean,
            ): Boolean = NginxFiles.isNginxConfig(file)
        }

        override val diagnosticsCustomizer: LspDiagnosticsCustomizer = object : LspDiagnosticsSupport() {
            override fun getMessage(diagnostic: Diagnostic): String = NginxMessages.forJetBrains(super.getMessage(diagnostic))

            override fun getTooltip(diagnostic: Diagnostic): String = NginxMessages.forJetBrains(super.getTooltip(diagnostic))

            override fun createAnnotation(
                holder: AnnotationHolder,
                diagnostic: Diagnostic,
                textRange: TextRange,
                quickFixes: List<IntentionAction>,
            ) {
                super.createAnnotation(holder, diagnostic, textRange, quickFixes + NginxQuickFixes.forDiagnostic(diagnostic, getMessage(diagnostic)))
                RatingPrompt.getInstance().onSuccessfulUse(project)
            }
        }

        // The server only sends "Open in CertView" lenses when CertView is installed (see getWorkspaceConfiguration).
        override val codeLensCustomizer: LspCodeLensCustomizer = object : LspCodeLensSupport() {
            override fun shouldDisplayCodeLens(file: VirtualFile, codeLens: CodeLens): Boolean {
                codeLens.command?.let { it.title = NginxCertView.lensTitle(it.title) }
                return codeLens.command?.command != NginxCertView.OPEN_COMMAND || NginxCertView.isInstalled()
            }

            override fun codeLensClicked(lspClient: LspClient, contextFile: VirtualFile, command: Command, mouseEvent: MouseEvent?) {
                if (!openInCertView(command)) super.codeLensClicked(lspClient, contextFile, command, mouseEvent)
            }
        }

        override val commandsCustomizer: LspCommandsCustomizer = object : LspCommandsSupport() {
            override fun executeCommand(lspClient: LspClient, contextFile: VirtualFile, command: Command) {
                if (!executePluginCommand(command)) super.executeCommand(lspClient, contextFile, command)
            }
        }
    }

    private fun executePluginCommand(command: Command): Boolean {
        if (openInCertView(command)) return true
        if (command.command != INGRESS_MIGRATION_GUIDE_COMMAND) return false
        BrowserUtil.browse(INGRESS_MIGRATION_GUIDE_URL)
        return true
    }

    private fun openInCertView(command: Command): Boolean {
        if (command.command != NginxCertView.OPEN_COMMAND) return false
        val uri = command.arguments?.firstOrNull()?.let(::argumentText) ?: return true
        NginxCertView.open(project, uri)
        return true
    }

    // lsp4j hands command arguments over as Gson elements.
    private fun argumentText(argument: Any): String =
        (argument as? JsonPrimitive)?.asString ?: argument.toString().trim('"')

    companion object {
        private const val INGRESS_MIGRATION_GUIDE_COMMAND = "nginx.openIngressMigrationGuide"
        private const val INGRESS_MIGRATION_GUIDE_URL =
            "https://github.com/JuanTorchia/gmm-nginx-vscode/blob/main/docs/ingress-nginx-migration.md"
    }
}

/** Server messages name VS Code settings; point to the JetBrains settings page instead. */
internal object NginxMessages {
    private const val SETTINGS_PAGE = "Settings | Languages & Frameworks | NGINX"

    fun forJetBrains(message: String): String = message
        .replace(
            """Turn off "nginx.validate.missingCertificates" if it exists only on the server.""",
            "Turn off '${NginxConfigurable.MISSING_CERTIFICATES_LABEL}' in $SETTINGS_PAGE if it exists only on the server.",
        )
        .replace(
            """add it to "nginx.validate.ignoredDirectives".""",
            "add it to '${NginxConfigurable.IGNORED_DIRECTIVES_LABEL}' in $SETTINGS_PAGE (Alt+Enter does it for this project).",
        )
}
