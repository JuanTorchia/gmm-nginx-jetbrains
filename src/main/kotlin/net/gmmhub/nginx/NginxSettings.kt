package net.gmmhub.nginx

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service

/** Application-wide settings, sent to the language server as the `nginx` configuration section. */
@Service(Service.Level.APP)
@State(name = "NginxSettings", storages = [Storage("gmm-nginx.xml")])
class NginxSettings : SimplePersistentStateComponent<NginxSettings.SettingsState>(SettingsState()) {

    class SettingsState : BaseState() {
        var nodePath by string()
        var nginxPath by string()
        var validationEnabled by property(true)
        var unknownDirectives by property(true)
        var ignoredDirectives by string()
        var missingCertificates by property(true)
        var tlsLintEnabled by property(true)
        var tlsProfile by string(DEFAULT_TLS_PROFILE)
        var tlsDisabledRules by string()
        var securityLintEnabled by property(true)
        var securityDisabledRules by string()
        var certificateDiagnostics by property(true)
        var expiryWarningDays by property(DEFAULT_EXPIRY_WARNING_DAYS)
        var certificatesOutsideProject by property(false)
        var completionEnabled by property(true)
        var certViewCodeLens by property(true)
        var cveEnabled by property(true)
        var nginxVersion by string()
        var parameterHints by property(true)
        var alignValues by property(true)
        var testRunner by string(TEST_RUNNER_LOCAL)
        var dockerImage by string(DEFAULT_DOCKER_IMAGE)
        var dockerContainer by string()
    }

    /** Node.js executable; empty means "find node on PATH". */
    var nodePath: String
        get() = state.nodePath.orEmpty()
        set(value) {
            state.nodePath = value.trim().ifEmpty { null }
        }

    /** nginx executable for `nginx -t`; empty means "find nginx on PATH". */
    var nginxPath: String
        get() = state.nginxPath.orEmpty()
        set(value) {
            state.nginxPath = value.trim().ifEmpty { null }
        }

    var validationEnabled: Boolean
        get() = state.validationEnabled
        set(value) {
            state.validationEnabled = value
        }

    var unknownDirectives: Boolean
        get() = state.unknownDirectives
        set(value) {
            state.unknownDirectives = value
        }

    /** Directive names never reported as unknown, separated by spaces, commas or new lines. */
    var ignoredDirectives: String
        get() = state.ignoredDirectives.orEmpty()
        set(value) {
            state.ignoredDirectives = normalizeList(value)
        }

    var missingCertificates: Boolean
        get() = state.missingCertificates
        set(value) {
            state.missingCertificates = value
        }

    var tlsLintEnabled: Boolean
        get() = state.tlsLintEnabled
        set(value) {
            state.tlsLintEnabled = value
        }

    var tlsProfile: String
        get() = state.tlsProfile?.takeIf { it in TLS_PROFILES } ?: DEFAULT_TLS_PROFILE
        set(value) {
            state.tlsProfile = value
        }

    var tlsDisabledRules: String
        get() = state.tlsDisabledRules.orEmpty()
        set(value) {
            state.tlsDisabledRules = normalizeList(value)
        }

    var securityLintEnabled: Boolean
        get() = state.securityLintEnabled
        set(value) {
            state.securityLintEnabled = value
        }

    var securityDisabledRules: String
        get() = state.securityDisabledRules.orEmpty()
        set(value) {
            state.securityDisabledRules = normalizeList(value)
        }

    var certificateDiagnostics: Boolean
        get() = state.certificateDiagnostics
        set(value) {
            state.certificateDiagnostics = value
        }

    var expiryWarningDays: Int
        get() = state.expiryWarningDays.coerceAtLeast(0)
        set(value) {
            state.expiryWarningDays = value.coerceAtLeast(0)
        }

    /** Read certificate and key files outside the project (VS Code: `allowOutsideWorkspace`). */
    var certificatesOutsideProject: Boolean
        get() = state.certificatesOutsideProject
        set(value) {
            state.certificatesOutsideProject = value
        }

    var completionEnabled: Boolean
        get() = state.completionEnabled
        set(value) {
            state.completionEnabled = value
        }

    /** Show "Open in CertView" above certificate directives; only applies when CertView is installed. */
    var certViewCodeLens: Boolean
        get() = state.certViewCodeLens
        set(value) {
            state.certViewCodeLens = value
        }

    /** Check the nginx version against the nginx.org security advisories (`sec-cve`). */
    var cveEnabled: Boolean
        get() = state.cveEnabled
        set(value) {
            state.cveEnabled = value
        }

    /** nginx version for the CVE check; empty means ask `nginx -v`. */
    var nginxVersion: String
        get() = state.nginxVersion.orEmpty()
        set(value) {
            state.nginxVersion = value.trim().ifEmpty { null }
        }

    var parameterHints: Boolean
        get() = state.parameterHints
        set(value) {
            state.parameterHints = value
        }

    var alignValues: Boolean
        get() = state.alignValues
        set(value) {
            state.alignValues = value
        }

    /** Where Test Configuration runs nginx: [TEST_RUNNER_LOCAL], [TEST_RUNNER_DOCKER_IMAGE] or [TEST_RUNNER_DOCKER_CONTAINER]. */
    var testRunner: String
        get() = state.testRunner?.takeIf { it in TEST_RUNNERS } ?: TEST_RUNNER_LOCAL
        set(value) {
            state.testRunner = value.takeIf { it in TEST_RUNNERS } ?: TEST_RUNNER_LOCAL
        }

    var dockerImage: String
        get() = state.dockerImage?.takeIf { it.isNotBlank() } ?: DEFAULT_DOCKER_IMAGE
        set(value) {
            state.dockerImage = value.trim().ifEmpty { DEFAULT_DOCKER_IMAGE }
        }

    var dockerContainer: String
        get() = state.dockerContainer.orEmpty()
        set(value) {
            state.dockerContainer = value.trim().ifEmpty { null }
        }

    /** Disables one TLS or security rule everywhere. */
    fun disableRule(code: String) {
        when {
            code in TLS_RULES -> tlsDisabledRules = "$tlsDisabledRules $code"
            code in SECURITY_RULES -> securityDisabledRules = "$securityDisabledRules $code"
        }
    }

    /**
     * The `nginx` section of the VS Code extension's settings. [projectIgnoredDirectives] and [projectTlsProfile]
     * come from [NginxProjectSettings]; [certViewInstalled] hides the CertView CodeLens when nothing can open it.
     */
    fun asLspConfiguration(
        projectIgnoredDirectives: List<String> = emptyList(),
        projectTlsProfile: String? = null,
        certViewInstalled: Boolean = false,
    ): Map<String, Any> = mapOf(
        "validate" to mapOf(
            "enable" to validationEnabled,
            "unknownDirectives" to unknownDirectives,
            "ignoredDirectives" to (splitList(ignoredDirectives) + projectIgnoredDirectives).distinct(),
            "missingCertificates" to missingCertificates,
        ),
        "tls" to mapOf(
            "profile" to (projectTlsProfile ?: tlsProfile),
            "lint" to mapOf("enable" to tlsLintEnabled, "disabledRules" to splitList(tlsDisabledRules)),
        ),
        "security" to mapOf(
            "lint" to mapOf("enable" to securityLintEnabled, "disabledRules" to splitList(securityDisabledRules)),
        ),
        "certificates" to mapOf(
            "diagnostics" to certificateDiagnostics,
            "expiryWarningDays" to expiryWarningDays,
            "allowOutsideWorkspace" to certificatesOutsideProject,
        ),
        "completion" to mapOf("enable" to completionEnabled),
        "certView" to mapOf("codeLens" to (certViewCodeLens && certViewInstalled)),
        "cve" to mapOf("enable" to cveEnabled),
        "version" to nginxVersion,
        "executablePath" to nginxPath,
        "inlayHints" to mapOf("parameterNames" to parameterHints),
        "format" to mapOf("alignValues" to alignValues),
    )

    companion object {
        const val DEFAULT_TLS_PROFILE = "intermediate"
        const val DEFAULT_EXPIRY_WARNING_DAYS = 30

        /** Same profiles as the VS Code `nginx.tls.profile` setting. */
        val TLS_PROFILES: Map<String, String> = linkedMapOf(
            "intermediate" to "Mozilla intermediate (TLSv1.2 and TLSv1.3)",
            "modern" to "Mozilla modern (TLSv1.3 only)",
        )

        val TLS_RULES = listOf(
            "tls-weak-protocol", "tls-protocol-not-in-profile", "tls-weak-cipher", "tls-cipher-not-in-profile",
            "tls-hsts-missing", "tls-hsts-short-max-age", "tls-ocsp-no-resolver", "tls-prefer-server-ciphers",
            "tls-weak-dhparam", "tls-session-tickets",
        )

        val SECURITY_RULES = listOf(
            "sec-alias-traversal", "sec-add-header-inheritance", "sec-host-spoofing", "sec-server-tokens",
            "sec-if-in-location", "sec-allow-without-deny", "sec-no-default-server", "sec-valid-referers-none",
            "sec-add-header-content-type", "sec-unanchored-regex", "sec-autoindex", "sec-cors-credentials",
            "sec-https-downgrade", "sec-stale-dns", "sec-redos", "sec-cve",
        )

        const val TEST_RUNNER_LOCAL = "local"
        const val TEST_RUNNER_DOCKER_IMAGE = "docker-image"
        const val TEST_RUNNER_DOCKER_CONTAINER = "docker-container"
        val TEST_RUNNERS: Map<String, String> = linkedMapOf(
            TEST_RUNNER_LOCAL to "Local nginx",
            TEST_RUNNER_DOCKER_IMAGE to "Docker image (mounts the config read-only)",
            TEST_RUNNER_DOCKER_CONTAINER to "Running Docker container (docker exec)",
        )
        const val DEFAULT_DOCKER_IMAGE = "nginx:stable-alpine"


        private val SEPARATORS = Regex("""[\s,;]+""")

        fun splitList(value: String?): List<String> = value.orEmpty().split(SEPARATORS).filter { it.isNotEmpty() }.distinct()

        /** Stored lists are space separated; an empty list is not stored. */
        fun normalizeList(value: String?): String? = splitList(value).joinToString(" ").ifEmpty { null }

        fun getInstance(): NginxSettings = service()
    }
}
