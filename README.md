# NGINX Configuration Linter (GMM) for JetBrains IDEs

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/37051?label=JetBrains%20Marketplace&logo=jetbrains)](https://plugins.jetbrains.com/plugin/37051-nginx-config-gmm-)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/37051?label=Downloads)](https://plugins.jetbrains.com/plugin/37051-nginx-config-gmm-)
[![Star on GitHub](https://img.shields.io/github/stars/JuanTorchia/gmm-nginx-jetbrains?style=social&label=Star%20on%20GitHub)](https://github.com/JuanTorchia/gmm-nginx-jetbrains)
[![Build](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/build.yml/badge.svg)](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/build.yml)
[![CodeQL](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/codeql.yml/badge.svg)](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/codeql.yml)
[![Bundled server drift](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/server-pin-check.yml/badge.svg)](https://github.com/JuanTorchia/gmm-nginx-jetbrains/actions/workflows/server-pin-check.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

**nginx configuration support that actually lints, free, for IntelliJ IDEA, PyCharm and other JetBrains IDEs.**
Catch the mistakes `nginx -t` would refuse (a directive in the wrong block, the wrong number of arguments,
`proxy_pass` without a scheme, an unclosed `{`) while you type, with the nginx.org documentation one hover away.

The plugin runs the same language server as the
[NGINX Config extension for VS Code](https://marketplace.visualstudio.com/items?itemName=gmm.gmm-nginx-vscode)
(also on [Open VSX](https://open-vsx.org/extension/gmm/gmm-nginx-vscode)), so the rules are identical in both
editors. Security lint, TLS lint, formatting, `nginx -t` and documentation, which Nginx Configuration Pro sells,
are free here; see [How it compares](#why-this-plugin--how-it-compares).

Open source on GitHub. If it helps you, a [star](https://github.com/JuanTorchia/gmm-nginx-jetbrains) helps others
find it. *Help | NGINX Config (GMM): Star on GitHub / Report Issue* gets you there from the IDE.

Built and maintained by [Juan Torchia](https://github.com/JuanTorchia) as part of
[GMM Software Solutions](https://gmmhub.net/). Product page: [gmmhub.net/products/nginx-jetbrains](https://gmmhub.net/products/nginx-jetbrains).

## Release quality and cadence

Changes accumulate on `main` under [Next release](CHANGELOG.md#next-release). Merging a change does not publish it.
Stable releases are limited to at most one per week, scheduled for Monday. Before publication, the candidate must
have green [build and test](.github/workflows/build.yml), [Plugin Verifier](.github/workflows/build.yml),
[security](.github/workflows/build.yml) and [CodeQL](.github/workflows/codeql.yml) evidence, plus a current green
[Bundled server drift](.github/workflows/server-pin-check.yml) check. Only a CVE remediation or a critical crash fix
may bypass the Monday schedule.

The project does not have a JetBrains Marketplace EAP channel configured. If one is added, its availability and
opt-in instructions will be announced publicly. See the [release policy](RELEASE_POLICY.md) for the full gate and
reproducible commands, [GitHub Releases](https://github.com/JuanTorchia/gmm-nginx-jetbrains/releases) for published
history, [CONTRIBUTING](CONTRIBUTING.md) for contributor checks, and [SECURITY](SECURITY.md) for private reporting.

## Features

- **Validation** against all 841 directives of nginx and its official modules: unknown directives, directives in
  the wrong context (`http`, `server`, `location`, `upstream`, `stream`, `mail`, `if`, `limit_except`, …), wrong
  argument counts, block structure, `proxy_pass` without a scheme and missing certificate files.
  Third-party module directives (Lua/OpenResty, headers-more, Brotli, Passenger, ModSecurity, GeoIP2, VTS) are known.
- **Security lint** inspired by gixy: `alias` traversal, `add_header` inheritance, Host header spoofing,
  CORS with any origin and credentials, HTTPS servers redirecting to `http://`, host names in `proxy_pass` resolved
  only at startup, `autoindex`, `server_tokens`, `if` in `location`, `allow` without `deny all`, missing
  `default_server`, `valid_referers none`, `add_header Content-Type`, unanchored regex locations, and **ReDoS**
  in `location`/`if`/`rewrite`/`map`/`server_name` regexes.
- **CVE advisor**: your nginx version (from `nginx -v` or the settings) against every nginx.org security advisory,
  shown on the directive that enables the vulnerable feature, with the release that fixes it.
- **TLS lint** against the [TLSRef Configurator](https://configurator.tlsref.org/) intermediate or modern
  profile: protocols, ciphers, DH parameters, HSTS, OCSP stapling, cipher order, session tickets.
- **ingress-nginx migration** in Kubernetes Ingress and Helm values YAML: annotation docs, completion and value
  validation; retirement, deprecated annotation and risky snippet diagnostics; and mappings to Gateway API,
  Traefik and F5 NGINX Ingress. YAML keeps the IDE's native highlighting and formatting.
- **ingress-nginx Migration Report** in *Tools | NGINX*: a Markdown report of every ingress-nginx annotation and
  resource in the project with its Gateway API, Traefik, F5 NGINX Ingress and HAProxy equivalent, risky snippets,
  validated HTTPRoute drafts and a cutover checklist.
- **Kubernetes Gateway API v1/v1beta1** completion, official-CRD hover and workspace validation for Gateways,
  listeners, HTTP/gRPC/TLS routes, Services, ReferenceGrants, filters and TLS certificates.
- **Certificates** behind `ssl_certificate`, `ssl_certificate_key`, `ssl_trusted_certificate` and friends: hover
  with subject, SANs, issuer and expiry; diagnostics for expired or expiring certificates, keys that do not match,
  names outside the SANs and incomplete chains. Private keys are never shown.
- **Quick fixes** (<kbd>Alt</kbd>+<kbd>Enter</kbd>): TLS fixes, *Ignore unknown directive in this project*,
  *Turn off rule*, *Suppress on this line* (`# gmm-lint-disable-next-line <rule>`).
- **Completion** of the directives valid in the current block, `on | off` choices, and upstream names after
  `proxy_pass`, `fastcgi_pass`, `grpc_pass`, ….
- **Hover documentation** from nginx.org: syntax, default, contexts, module, version and NGINX Plus badge, plus
  all 258 embedded variables (`$host`, `$arg_*`, …). Completion of variables after `$` and named locations after `@`.
- **Parameter hints and Parameter Info** from the nginx.org syntax (`rewrite regex: … replacement: …`).
- **Navigation**: go to the `upstream` behind `proxy_pass`, to `@named` locations, to where a variable is set, and to
  `include` files (globs list every match).
- **Find Usages and Rename** for upstreams (across files), named locations and your own variables.
- **Refactorings**: add an IPv6 `listen`, add an HTTP to HTTPS redirect server, extract directives to an include,
  inline an include.
- **Convert to Caddyfile / Traefik dynamic YAML** from *Tools | NGINX* or the editor menu. The language server
  converts the server under the caret (or every server in the file), opens the result in a side-by-side editor and
  preserves unsupported directives as `TODO` comments.
- **Reformat Code** with the server's formatter, which re-indents, lines up `map`/`geo`/`types` values and never
  joins or deletes lines.
- **Structure view, breadcrumbs and folding** by block.
- **48 live templates**: `server-proxy`, `server-static`, `server-ssl`, `spa`, `location-php`, `websocket`, `grpc`,
  `redirect-https`, `security-headers`, `hsts`, `cors`, `ssl-intermediate`, `ssl-modern`, `ocsp`, `gzip`,
  `limit-req`, `proxy-cache`, `log-json`, `stream-proxy` and more. Type the name and press <kbd>Tab</kbd>.
- **Test Configuration (nginx -t)** in *Tools | NGINX* and the context menus: runs a local nginx, a Docker image with
  the config folder mounted read-only (no nginx install needed), or `docker exec` in a running container, and links
  to the line nginx blames.
- **Follow nginx Log…** in *Tools | NGINX*: tails the config's `error_log`/`access_log` files, any log file, or a
  container's output in the *NGINX Logs* tool window.
- **CertView integration**: with the free
  [CertView X.509](https://plugins.jetbrains.com/plugin/30727-x-509-certificate-viewer) plugin installed,
  *Open in CertView* appears above certificate directives.
- **Syntax highlighting** from the VS Code extension's TextMate grammar.

![Diagnostics, security and TLS lint](screenshots/01-diagnostics.png)

![Docker template detected as nginx](screenshots/02-docker-template.png)

`demo/` reproduces these screenshots in `./gradlew runIde`.

## Why this plugin / How it compares

One plugin for editing, linting and testing nginx configs, free and MIT-licensed, with the same rules as the
VS Code extension. The trade-off: it needs Node.js and a 2026.1.4+ IDE, and it is much newer and less installed
than the established plugins below, several of which are actively maintained and may suit you better.

Every nginx plugin on JetBrains Marketplace, as of December 2026. Features are summarized from each plugin's
Marketplace page; releases and downloads are from the Marketplace API, licenses from the source repositories.

| Plugin | Price | Source | Latest release | Downloads | Focus |
|---|---|---|---|---|---|
| **NGINX Configuration Linter (GMM)** (this plugin) | Free | [GitHub](https://github.com/JuanTorchia/gmm-nginx-jetbrains), MIT | 0.4.0 | under 100 | Validation against 841 directives, security and TLS lint, CVE advisor, formatter, `nginx -t` locally or in Docker, Caddy/Traefik conversion, ingress-nginx and Gateway API. Needs Node.js |
| [Nginx Configuration](https://plugins.jetbrains.com/plugin/15461-nginx-configuration) (meanmail) | Free | [GitHub](https://github.com/meanmail-dev/nginx-intellij-plugin), meanmail.dev plugin license | 2026.5.0, 2026-12-02; actively maintained | 2.9M | Highlighting, context-filtered completion, unknown-directive and structure validation, include navigation, structure view, folding, Lua blocks |
| [Nginx Configuration Pro](https://plugins.jetbrains.com/plugin/18280-nginx-configuration-pro) (meanmail) | Paid | Closed | 202627.0, 2026-11-26; actively maintained | 275K | Security analyzer with checks compared against Gixy-Next, CVE advisor, ReDoS detection and one-click fixes, on top of the free plugin |
| [nginx Support](https://plugins.jetbrains.com/plugin/4415-nginx-support) | Free | [GitHub](https://github.com/ishchenko/idea-nginx), WTFPL | 0.1.9, 2019-10-27 | 277K | Highlighting, completion, inspections; run, reload and stop nginx from the IDE |
| [nginx-support](https://plugins.jetbrains.com/plugin/26536-nginx-support) | Free | [GitHub](https://github.com/wangtaicheng/idea-nginx), WTFPL | 3.0.0, 2026-09-16 | 28K | Continuation of nginx Support for current IDEs |
| [Nginx Configuration Formatter](https://plugins.jetbrains.com/plugin/30013-nginx-configuration-formatter) | Free | [GitHub](https://github.com/AyakuraYuki/nginx-configuration-formatter), Apache-2.0 | 1.2.0, 2026-03-04 | 11K | Reformatting (nginxbeautifier), highlighting, folding |
| [Nginx Lens](https://plugins.jetbrains.com/plugin/31537-nginx-lens) | Free | [GitHub](https://github.com/crlny/nginx-lens), Apache-2.0 | 0.8.1, 2026-05-06 | 5.9K | Inspections, completion, hover docs, formatting, snippets, `nginx -t`; English and Chinese UI |
| [NGINX Configuration Language](https://plugins.jetbrains.com/plugin/31042-nginx-configuration-language) | Free | [GitHub](https://github.com/l2dy/intellij-nginx-plugin), MIT | 2026.1.12, 2026-04-20 | 3.8K | Open source fork of nginx-intellij-plugin: completion, quick documentation for directives and variables, Smart Enter, conservative formatter |
| [Gixy](https://plugins.jetbrains.com/plugin/30510-gixy) (GetPageSpeed) | Free | [GitHub](https://github.com/GetPageSpeed/gixy-jetbrains), Apache-2.0 | 0.1.0, 2026-03-06 | 2.7K | gixy security analysis, 30+ checks with quick fixes; bundles the gixy binary |
| [Nginx Companion](https://plugins.jetbrains.com/plugin/33097-nginx-companion) | Free | [GitHub](https://github.com/GapHunterLabs/nginx-companion), Apache-2.0 | 0.1.4, 2026-09-25 | 130 | Highlighting and completion from the nginx.org catalog; detects files by content |
| [Ingress-NGINX Retirement Lint](https://plugins.jetbrains.com/plugin/34622-ingress-nginx-retirement-lint) (readystack) | Free per file; project sweep and report paid | [GitHub](https://github.com/jmshinhwa/readystack-themes/tree/main/ingress-nginx-retirement-lint/jetbrains) | 1.0.0, 2026-09-28 | 36 | Gateway API replacements for retired ingress-nginx annotations, 30 rules, offline |

A feature-by-feature comparison with Nginx Configuration Pro is in [docs/competitive.md](docs/competitive.md).

## Try each feature

The seven commented files in [`examples/`](examples/) are opened and asserted by CI through the bundled language server.

| Feature | Example |
|---|---|
| Validation, completion, hover, navigation and formatting | [`production-ready.conf`](examples/production-ready.conf) |
| Directive and proxy diagnostics | [`diagnostics.conf`](examples/diagnostics.conf) |
| TLS/security lint and quick fixes | [`tls-security.conf`](examples/tls-security.conf) |
| Certificate/key checks | [`certificate-checks.conf`](examples/certificate-checks.conf) |
| Caddy and Traefik conversion | [`proxy-conversion.conf`](examples/proxy-conversion.conf) |
| ingress-nginx migration guidance | [`ingress-nginx.yaml`](examples/ingress-nginx.yaml) |
| Gateway API validation | [`gateway-api.yaml`](examples/gateway-api.yaml) |

## Requirements

- A JetBrains IDE 2026.1.4 or later with platform LSP support: IntelliJ IDEA, WebStorm, PhpStorm, PyCharm,
  DataSpell, RubyMine, CLion, DataGrip, GoLand, Rider or RustRover.
- **Node.js** (current LTS) to run the language server. `node` from `PATH`, or the path set in
  *Settings | Languages & Frameworks | NGINX*. Without it, highlighting and live templates still work and the IDE
  shows a warning with a link to the settings.
- Optional: `nginx` on `PATH` (or set in the settings) for *Test Configuration*.

## Which files are nginx files

- By name: `nginx.conf`, `nginx*.conf`, `*.nginx`, `*.nginxconf`, `*.nginx.conf`, `fastcgi_params`,
  `fastcgi.conf`, `scgi_params`, `uwsgi_params`, `proxy_params`, and their Jinja templates `nginx*.conf.j2`, `*.nginx.j2`.
- By location, when the content looks like nginx: files in `sites-available/` and `sites-enabled/`, `.conf` files
  in `conf.d/`, `*.conf.template` (official Docker image), `*.conf.j2` (Ansible) and `.conf`/`.template` files under
  an `nginx/` folder.
  Apache files (`<VirtualHost>`) and php-fpm pools in the same folders are left alone.
- Any other `.conf` file that starts like a main config (`user`, `worker_processes`, `events {`, `http {`) or has a
  `server {` block with `listen`/`server_name`.

Content detection only applies to local files the IDE treats as plain text, INI, Properties or TextMate, so files
another plugin claims stay with that plugin.

## Settings

*Settings | Languages & Frameworks | NGINX*

<!-- settings:start -->
| Setting | Default | Description |
|---|---|---|
| This project: Ignored directives | empty | Directives of your nginx modules. Stored in `.idea/gmm-nginx.xml` to share with the team. |
| This project: TLSRef profile | same as all projects | Overrides the profile for this project. |
| Node.js executable | empty | Empty means `node` from `PATH`. |
| nginx executable | empty | For *Test Configuration*. Empty means `nginx` from `PATH`. |
| Validate nginx files | on | Also: report unknown directives, ignored directives, report missing certificate files. |
| Check TLS settings against the TLSRef profile | on, intermediate | Plus a list of turned-off TLS rules. |
| Report security misconfigurations | on | Plus a list of turned-off security rules. |
| Test Configuration runs | Local nginx | Or a Docker image (default `nginx:stable-alpine`) or a running container. |
| Report known vulnerabilities | on | CVE advisor; *nginx version* empty means `nginx -v`. |
| Inspect certificates and keys | on, 30 days | Expiry warning days; reading certificates outside the project is off by default. |
| Complete directives and values | on | Live templates stay available. |
| Show parameter names before arguments | on | Inlay hints. |
| Align map, geo and types values | on | When reformatting. |
| Show "Open in CertView" | on | Only when CertView X.509 is installed. |
<!-- settings:end -->

This table is generated from the Kotlin settings model with `node scripts/generate-readme-settings.cjs`.

Saving restarts the language server in every open project. *Tools | NGINX | Restart NGINX Language Server* does it
by hand, for example after installing Node.js.

![Settings](screenshots/03-settings.png)

## Install

| Channel | Install or learn more |
|---|---|
| JetBrains Marketplace | [Install NGINX Configuration Linter (GMM)](https://plugins.jetbrains.com/plugin/37051-nginx-config-gmm-) from *Settings | Plugins | Marketplace*. |
| GitHub release | [Download the ZIP](https://github.com/JuanTorchia/gmm-nginx-jetbrains/releases) and choose *Install Plugin from Disk*. |
| GMM Hub | [Product page, setup guidance and support](https://gmmhub.net/products/nginx-jetbrains) |
| VS Code | [VS Code Marketplace](https://marketplace.visualstudio.com/items?itemName=gmm.gmm-nginx-vscode) or [Open VSX](https://open-vsx.org/extension/gmm/gmm-nginx-vscode) |

## FAQ and troubleshooting

**Why do I only get highlighting and templates?** The language server needs Node.js. Run `node --version`, set its full path under *Settings | Languages & Frameworks | NGINX*, then restart the language server from *Tools | NGINX*.

**Why is a `.conf` file not detected?** Use a supported name/directory from [Which files are nginx files](#which-files-are-nginx-files). Files claimed by another language plugin are deliberately left alone.

**Why is a certificate reported missing?** Files are resolved inside the project by default. Turn off *Report missing certificate files* when they exist only on the server; enable outside-project reads only when local access is intentional.

**Why is a custom directive unknown?** Add only your compiled module's directive names to *Ignored directives* for the project. The setting is stored in `.idea/gmm-nginx.xml` so the team shares it.

**Where should questions go?** Use [GitHub Discussions](https://github.com/JuanTorchia/gmm-nginx-jetbrains/discussions) for setup/configuration help and the structured issue forms for reproducible plugin defects.

## Development

Requirements: JDK 21 (Gradle toolchains can provision it).

```bash
./gradlew test          # unit and platform tests
./gradlew buildPlugin   # build/distributions/gmm-nginx-jetbrains-<version>.zip
./gradlew runIde        # IntelliJ IDEA sandbox that opens demo/
./gradlew verifyPlugin  # Plugin Verifier on the IDEs in build.gradle.kts
./gradlew corpusTest    # fetch 139 pinned public files and exercise the bundled LSP
```

Each IDE the verifier downloads takes 3-4 GB once extracted. To reuse IDEs already on disk:

```bash
./gradlew verifyPlugin -PverifierLocalIdes=/path/to/idea-2026.1,/path/to/pycharm-2026.1
```

### Bundled language server

`server.js`, the TextMate grammar and the language configuration come from a released `gmm-nginx-vscode` VSIX on
Open VSX, pinned by version and SHA-256 in `gradle.properties` (`nginxServerVersion`, `nginxServerSha256`).
To move to a new release:

1. Publish the VS Code extension release to Open VSX.
2. `curl -sL https://open-vsx.org/api/gmm/gmm-nginx-vscode/<version>/file/gmm.gmm-nginx-vscode-<version>.vsix | sha256sum`
3. Update both properties, run `./gradlew clean test buildPlugin`, check the demo in `./gradlew runIde`, and mention
   the server version in the change notes in `plugin.xml`.

### Real-world corpus

`test/corpus/sources.json` pins 139 nginx configs, ingress manifests and Gateway API examples from four licensed
public repositories. `./gradlew corpusTest` downloads them into the ignored `.cache` directory, opens every file
through the exact bundled LSP and enforces sub-second startup and 5,001-line diagnostic budgets. The regular
`check` task and CI both depend on it.

### Release

Follow [RELEASE_POLICY.md](RELEASE_POLICY.md). Creating a GitHub release triggers the
[JetBrains Marketplace Release](.github/workflows/jetbrains-marketplace-release.yml) workflow, so a pull request,
merge, or changelog entry does not publish a plugin version.

## License

[MIT](LICENSE)
