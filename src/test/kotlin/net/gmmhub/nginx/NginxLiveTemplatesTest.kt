package net.gmmhub.nginx

import com.intellij.codeInsight.template.impl.TemplateManagerImpl
import com.intellij.codeInsight.template.impl.TemplateSettings
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class NginxLiveTemplatesTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        TemplateManagerImpl.setTemplateTesting(testRootDisposable)
    }

    fun `test ports every VS Code snippet`() {
        val names = TemplateSettings.getInstance().templates.filter { it.groupName == "NGINX" }.map { it.key }
        assertContainsElements(names, "server-proxy", "server-static", "location-php", "upstream", "map-websocket")
    }

    fun `test expands in nginx files`() {
        myFixture.configureByText("nginx.conf", "gzip<caret>")
        expandAndFinish()
        assertTrue(myFixture.editor.document.text.startsWith("gzip on;"))
    }

    fun `test keeps nginx variables`() {
        myFixture.configureByText("nginx.conf", "map-websocket<caret>")
        expandAndFinish()
        assertTrue(myFixture.editor.document.text.contains("map \$http_upgrade \$connection_upgrade {"))
    }

    fun `test does not expand outside nginx files`() {
        myFixture.configureByText("notes.txt", "upstream<caret>")
        expandAndFinish()
        myFixture.checkResult("upstream<caret>")
    }

    private fun expandAndFinish() {
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)
        TemplateManagerImpl.getTemplateState(myFixture.editor)?.gotoEnd(false)
    }
}
