package net.gmmhub.nginx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NginxSettingsTest {
    @Test
    fun `splits and normalizes lists`() {
        assertEquals(listOf("lua_need_request_body", "more_set_headers"), NginxSettings.splitList(" lua_need_request_body,more_set_headers;\nlua_need_request_body "))
        assertEquals("a b", NginxSettings.normalizeList("a, b"))
        assertNull(NginxSettings.normalizeList(" ,; "))
    }

    @Test
    fun `sends the VS Code settings layout`() {
        val settings = NginxSettings()
        settings.ignoredDirectives = "app_directive"
        settings.tlsDisabledRules = "tls-session-tickets"
        val config = settings.asLspConfiguration(listOf("team_directive"), "modern", certViewInstalled = false)

        @Suppress("UNCHECKED_CAST")
        val validate = config["validate"] as Map<String, Any>
        assertEquals(listOf("app_directive", "team_directive"), validate["ignoredDirectives"])
        @Suppress("UNCHECKED_CAST")
        val tls = config["tls"] as Map<String, Any>
        assertEquals("modern", tls["profile"])
        assertEquals(mapOf("enable" to true, "disabledRules" to listOf("tls-session-tickets")), tls["lint"])
        assertEquals(mapOf("codeLens" to false), config["certView"])
        assertEquals(setOf("validate", "tls", "security", "certificates", "completion", "certView"), config.keys)
    }

    @Test
    fun `disables TLS and security rules in their own list`() {
        val settings = NginxSettings()
        settings.disableRule("tls-weak-cipher")
        settings.disableRule("sec-server-tokens")
        settings.disableRule("unknown-rule")
        assertEquals("tls-weak-cipher", settings.tlsDisabledRules)
        assertEquals("sec-server-tokens", settings.securityDisabledRules)
    }

    @Test
    fun `knows lint rules for line suppression`() {
        assertTrue(NginxQuickFixes.isLintRule("sec-alias-traversal"))
        assertTrue(NginxQuickFixes.isLintRule("cert-expired"))
        assertEquals("    # gmm-lint-disable-next-line tls-weak-protocol\n", NginxQuickFixes.suppressionComment("    ssl_protocols TLSv1;", "tls-weak-protocol"))
    }

    @Test
    fun `points server messages to the JetBrains settings`() {
        val message = NginxMessages.forJetBrains("""Unknown directive "foo"; add it to "nginx.validate.ignoredDirectives".""")
        assertTrue(message, message.contains("Settings | Languages & Frameworks | NGINX"))
    }
}
