package net.gmmhub.nginx

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import org.eclipse.lsp4j.Diagnostic

/** IDE-side quick fixes added to the server's diagnostics. */
internal object NginxQuickFixes {
    private val UNKNOWN_DIRECTIVE = Regex("""^Unknown directive "([^"]+)"""")

    /** [message] is the diagnostic text; lsp4j changed the type of `Diagnostic.message` in 2026.3. */
    fun forDiagnostic(diagnostic: Diagnostic, message: String): List<IntentionAction> {
        val code = diagnostic.code?.left ?: return emptyList()
        if (code == "unknown-directive") {
            val name = UNKNOWN_DIRECTIVE.find(message)?.groupValues?.get(1) ?: return emptyList()
            return listOf(IgnoreDirectiveFix(name))
        }
        if (!isLintRule(code)) return emptyList()
        val fixes = mutableListOf<IntentionAction>(SuppressOnLineFix(code, diagnostic.range.start.line))
        if (code in NginxSettings.TLS_RULES || code in NginxSettings.SECURITY_RULES) fixes += DisableRuleFix(code)
        return fixes
    }

    /** Rules that `# gmm-lint-disable-next-line` silences: TLS, security and certificate findings. */
    fun isLintRule(code: String): Boolean =
        code.startsWith("tls-") || code.startsWith("sec-") || code.startsWith("cert-") || code == "missing-certificate" || code == "unused-upstream"

    /** The comment line [SuppressOnLineFix] inserts above [line]. */
    fun suppressionComment(line: String, code: String): String =
        line.takeWhile { it == ' ' || it == '\t' } + "# gmm-lint-disable-next-line $code\n"
}

private abstract class SettingsFix : IntentionAction {
    override fun getFamilyName(): String = "NGINX"

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean = true

    override fun startInWriteAction(): Boolean = false

    override fun generatePreview(project: Project, editor: Editor, file: PsiFile): IntentionPreviewInfo = IntentionPreviewInfo.EMPTY

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        apply(project)
        NginxLspIntegrationProvider.restart(project)
    }

    abstract fun apply(project: Project)
}

/** Adds a third-party module directive to the project's ignored directives (shared in `.idea/gmm-nginx.xml`). */
private class IgnoreDirectiveFix(private val name: String) : SettingsFix() {
    override fun getText(): String = "Ignore unknown directive '$name' in this project"

    override fun apply(project: Project) = NginxProjectSettings.getInstance(project).ignoreDirective(name)
}

private class DisableRuleFix(private val code: String) : SettingsFix() {
    override fun getText(): String = "Turn off rule '$code' in all projects"

    override fun apply(project: Project) = NginxSettings.getInstance().disableRule(code)
}

/** Inserts `# gmm-lint-disable-next-line <rule>` above the line, which the server honours. */
private class SuppressOnLineFix(private val code: String, private val line: Int) : IntentionAction {
    override fun getText(): String = "Suppress '$code' on this line"

    override fun getFamilyName(): String = "NGINX"

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean =
        editor != null && line < editor.document.lineCount

    override fun startInWriteAction(): Boolean = true

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        val document = editor?.document ?: return
        val start = document.getLineStartOffset(line)
        val text = document.getText(TextRange(start, document.getLineEndOffset(line)))
        document.insertString(start, NginxQuickFixes.suppressionComment(text, code))
    }
}
