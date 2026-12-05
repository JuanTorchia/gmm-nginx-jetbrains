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
        assertEquals(
            setOf("validate", "tls", "security", "certificates", "completion", "certView", "cve", "version", "executablePath", "inlayHints", "format"),
            config.keys,
        )
        assertEquals(mapOf("enable" to true), config["cve"])
    }

    @Test
    fun `falls back to known test runners and the default image`() {
        val settings = NginxSettings()
        settings.testRunner = "podman"
        assertEquals(NginxSettings.TEST_RUNNER_LOCAL, settings.testRunner)
        settings.dockerImage = " "
        assertEquals(NginxSettings.DEFAULT_DOCKER_IMAGE, settings.dockerImage)
        settings.disableRule("sec-cve")
        assertEquals("sec-cve", settings.securityDisabledRules)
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

class NginxQuickFixesTest {
    private fun diagnostic(code: String) = org.eclipse.lsp4j.Diagnostic().apply {
        setCode(code)
        range = org.eclipse.lsp4j.Range(org.eclipse.lsp4j.Position(3, 0), org.eclipse.lsp4j.Position(3, 5))
    }

    @Test
    fun `offers fixes by rule`() {
        val unknown = NginxQuickFixes.forDiagnostic(diagnostic("unknown-directive"), """Unknown directive "lua_foo". It is not part of nginx""")
        assertEquals(listOf("Ignore unknown directive 'lua_foo' in this project"), unknown.map { it.text })
        val tls = NginxQuickFixes.forDiagnostic(diagnostic("tls-weak-cipher"), "Weak cipher")
        assertEquals(listOf("Suppress 'tls-weak-cipher' on this line", "Turn off rule 'tls-weak-cipher' in all projects"), tls.map { it.text })
        assertEquals(listOf("Suppress 'cert-expired' on this line"), NginxQuickFixes.forDiagnostic(diagnostic("cert-expired"), "Expired").map { it.text })
        assertTrue(NginxQuickFixes.forDiagnostic(diagnostic("invalid-args"), "Invalid").isEmpty())
    }
}
