package net.gmmhub.nginx

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType

/** Live templates apply in every file recognized as nginx. */
class NginxTemplateContextType : TemplateContextType("NGINX") {
    override fun isInContext(templateActionContext: TemplateActionContext): Boolean =
        templateActionContext.file.originalFile.virtualFile?.let(NginxFiles::isNginxConfig) == true
}
