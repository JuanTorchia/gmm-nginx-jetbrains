package net.gmmhub.nginx

import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import org.jetbrains.plugins.textmate.TextMateLanguage
import org.jetbrains.plugins.textmate.language.syntax.highlighting.TextMateSyntaxHighlighterFactory

/**
 * TextMate picks a grammar by exact file name or extension only; it ignores `filenamePatterns`.
 * Every file this plugin treats as nginx is highlighted as if it were named `nginx.conf`, so
 * `sites-available/example.com`, `conf.d/app.conf` and `default.conf.template` get the nginx grammar.
 * Other TextMate files go to the next factory, so plugins that use the same technique keep working.
 */
class NginxSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    private val textMate = TextMateSyntaxHighlighterFactory()

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter {
        if (virtualFile != null && NginxFiles.isNginxConfig(virtualFile)) {
            return textMate.getSyntaxHighlighter(project, GRAMMAR_FILE)
        }
        val next = LANGUAGE_FACTORY.allForLanguage(TextMateLanguage.LANGUAGE).firstOrNull { it !is NginxSyntaxHighlighterFactory }
        return (next ?: textMate).getSyntaxHighlighter(project, virtualFile)
    }

    companion object {
        private val GRAMMAR_FILE = LightVirtualFile("nginx.conf")

        internal fun grammarFile(file: VirtualFile?): VirtualFile? =
            if (file != null && NginxFiles.isNginxConfig(file)) GRAMMAR_FILE else file
    }
}
