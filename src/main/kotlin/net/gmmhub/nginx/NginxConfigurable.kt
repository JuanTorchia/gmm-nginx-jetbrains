package net.gmmhub.nginx

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindIntText
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer

/** Settings | Languages & Frameworks | NGINX: shared project settings on top, application-wide settings below. */
class NginxConfigurable(private val project: Project) : BoundConfigurable("NGINX") {
    private val settings = NginxSettings.getInstance()
    private val projectSettings = NginxProjectSettings.getInstance(project)

    override fun createPanel(): DialogPanel = panel {
        if (!project.isDefault) {
            group("This Project") {
                row("$IGNORED_DIRECTIVES_LABEL:") {
                    textField()
                        .bindText(projectSettings::ignoredDirectives)
                        .align(AlignX.FILL)
                        .comment("Directives of modules your nginx is built with. Stored in <code>.idea/gmm-nginx.xml</code>, so the team shares them.")
                }
                row("Mozilla TLS profile:") {
                    comboBox(
                        listOf(USE_DEFAULT) + NginxSettings.TLS_PROFILES.keys,
                        textListCellRenderer { if (it == USE_DEFAULT) "Same as all projects" else NginxSettings.TLS_PROFILES[it] ?: it },
                    ).bindItem(
                        { projectSettings.tlsProfile ?: USE_DEFAULT },
                        { projectSettings.tlsProfile = it?.takeIf { profile -> profile != USE_DEFAULT } },
                    )
                }
            }
        }
        group("All Projects") {
            row("Node.js executable:") {
                textFieldWithBrowseButton(
                    FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor().withTitle("Select Node.js Executable"),
                ).bindText(settings::nodePath)
                    .align(AlignX.FILL)
                    .comment("Leave empty to use <code>node</code> from PATH. Node.js runs the language server.")
            }
            row("nginx executable:") {
                textFieldWithBrowseButton(
                    FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor().withTitle("Select nginx Executable"),
                ).bindText(settings::nginxPath)
                    .align(AlignX.FILL)
                    .comment("Runs <code>nginx -t</code> and <code>nginx -v</code>. Leave empty to use <code>nginx</code> from PATH.")
            }
            row("Test Configuration runs:") {
                comboBox(NginxSettings.TEST_RUNNERS.keys, textListCellRenderer { NginxSettings.TEST_RUNNERS[it] ?: it })
                    .bindItem({ settings.testRunner }, { settings.testRunner = it ?: NginxSettings.TEST_RUNNER_LOCAL })
            }
            indent {
                row("Docker image:") {
                    textField()
                        .bindText(settings::dockerImage)
                        .comment("The config's folder is mounted read-only at <code>/etc/nginx</code>, without network access.")
                }
                row("Container:") {
                    textField()
                        .bindText(settings::dockerContainer)
                        .comment("Name or ID of a running container, for <code>docker exec … nginx -t</code> and its logs.")
                }
            }
            row {
                checkBox("Validate nginx files")
                    .bindSelected(settings::validationEnabled)
                    .comment("Directives checked by context and argument count, block structure and <code>proxy_pass</code> schemes.")
            }
            indent {
                row {
                    checkBox("Report unknown directives")
                        .bindSelected(settings::unknownDirectives)
                }
                row("$IGNORED_DIRECTIVES_LABEL:") {
                    textField()
                        .bindText(settings::ignoredDirectives)
                        .align(AlignX.FILL)
                        .comment("Separated by spaces or commas. Lua, headers-more, Brotli, Passenger, ModSecurity, GeoIP2 and VTS are always known.")
                }
                row {
                    checkBox(MISSING_CERTIFICATES_LABEL)
                        .bindSelected(settings::missingCertificates)
                        .comment("Turn off when certificates only exist on the server.")
                }
            }
            row {
                checkBox("Check TLS settings against the Mozilla profile:")
                    .bindSelected(settings::tlsLintEnabled)
                comboBox(
                    NginxSettings.TLS_PROFILES.keys,
                    textListCellRenderer { NginxSettings.TLS_PROFILES[it] ?: it },
                ).bindItem(
                    { settings.tlsProfile },
                    { settings.tlsProfile = it ?: NginxSettings.DEFAULT_TLS_PROFILE },
                )
            }
            indent {
                row("Turned-off TLS rules:") {
                    textField()
                        .bindText(settings::tlsDisabledRules)
                        .align(AlignX.FILL)
                        .comment(NginxSettings.TLS_RULES.joinToString(", ", prefix = "Rule IDs: "))
                }
            }
            row {
                checkBox("Report security misconfigurations")
                    .bindSelected(settings::securityLintEnabled)
                    .comment("<code>alias</code> traversal, dropped <code>add_header</code> headers, Host header spoofing, <code>allow</code> without <code>deny all</code>, and more.")
            }
            indent {
                row("Turned-off security rules:") {
                    textField()
                        .bindText(settings::securityDisabledRules)
                        .align(AlignX.FILL)
                        .comment(NginxSettings.SECURITY_RULES.joinToString(", ", prefix = "Rule IDs: "))
                }
            }
            row {
                checkBox("Report known vulnerabilities of the nginx version")
                    .bindSelected(settings::cveEnabled)
                    .comment("From the nginx.org security advisories, only for features the config uses.")
            }
            indent {
                row("nginx version:") {
                    textField()
                        .bindText(settings::nginxVersion)
                        .comment("For example <code>1.26.2</code>. Leave empty to ask <code>nginx -v</code>.")
                }
            }
            row {
                checkBox("Inspect certificates and keys")
                    .bindSelected(settings::certificateDiagnostics)
                    .comment("Expired or expiring certificates, keys that do not match, names outside the SANs and incomplete chains. Private keys are never shown.")
            }
            indent {
                row("Warn days before expiry:") {
                    intTextField(0..3650)
                        .bindIntText(settings::expiryWarningDays)
                }
                row {
                    checkBox("Read certificates outside the project")
                        .bindSelected(settings::certificatesOutsideProject)
                        .comment("For example <code>/etc/letsencrypt/live/…</code> on this machine. Off: such files are skipped.")
                }
            }
            row {
                checkBox("Complete directives and values")
                    .bindSelected(settings::completionEnabled)
            }
            row {
                checkBox("Show parameter names before arguments")
                    .bindSelected(settings::parameterHints)
                    .comment("For example <code>rewrite regex: ^/old replacement: /new</code>.")
            }
            row {
                checkBox("Align map, geo and types values when reformatting")
                    .bindSelected(settings::alignValues)
            }
            row {
                checkBox("Show \"Open in CertView\" above certificate directives")
                    .bindSelected(settings::certViewCodeLens)
                    .comment(
                        if (NginxCertView.isInstalled()) {
                            "Opens the certificate in the CertView X.509 plugin."
                        } else {
                            "Needs the free <a href=\"https://plugins.jetbrains.com/plugin/30727-x-509-certificate-viewer\">CertView X.509</a> plugin."
                        },
                    )
            }
        }
    }

    override fun apply() {
        super.apply()
        NginxLspIntegrationProvider.resetNodeWarnings()
        ProjectManager.getInstance().openProjects.forEach(NginxLspIntegrationProvider::restart)
    }

    companion object {
        const val MISSING_CERTIFICATES_LABEL = "Report missing certificate files"
        const val IGNORED_DIRECTIVES_LABEL = "Ignored directives"

        private const val USE_DEFAULT = ""
    }
}
