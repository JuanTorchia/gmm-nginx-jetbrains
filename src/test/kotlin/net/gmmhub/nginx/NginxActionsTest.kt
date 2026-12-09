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
    }
}
