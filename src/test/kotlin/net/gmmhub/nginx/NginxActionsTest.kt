package net.gmmhub.nginx

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class NginxActionsTest : BasePlatformTestCase() {
    fun `test tools actions are registered`() {
        val actions = ActionManager.getInstance()
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.TestConfiguration"), NginxTestConfigurationAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.FollowLog"), NginxFollowLogAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.ConvertToCaddy"), NginxConvertToCaddyAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.ConvertToTraefik"), NginxConvertToTraefikAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.RestartServer"), NginxRestartServerAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.IngressMigrationReport"), NginxIngressMigrationReportAction::class.java)
        assertInstanceOf(actions.getAction("net.gmmhub.nginx.StarOrReport"), NginxStarOrReportAction::class.java)
    }

    fun `test the migration report uses the request of the bundled server`() {
        val method = NginxLanguageServer::class.java.getMethod("ingressMigrationReport")
        assertEquals("nginx/ingressMigrationReport", method.getAnnotation(org.eclipse.lsp4j.jsonrpc.services.JsonRequest::class.java).value)
    }
}
