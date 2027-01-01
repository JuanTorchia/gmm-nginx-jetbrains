# Changelog

All notable changes to NGINX Configuration Linter (GMM) for JetBrains IDEs are documented here.

## Next release

- Check that conversions to Caddy and Traefik handle Unix sockets, starting with the first bundled server after 0.11.0.
- Check that duplicates, invalid nesting and undefined names `nginx -t` rejects are reported, starting with the same
  server.

## 0.5.0 - 2026-12-28

If you deployed a config converted to Caddy or Traefik that relies on access rules, convert it again and review the result.

### Added

- Unknown directives suggest the closest valid name, such as `proxy_pas` → `proxy_pass`, with a quick fix that changes
  only the name.

### Changed

- Conversions to Caddy and Traefik deny the requests covered by an access rule they cannot express, such as
  `auth_request`, `auth_jwt` or `ssl_verify_client`, and leave a `TODO`. Before, the location was proxied without the rule.
- Bundle NGINX Config language server and grammar 0.11.0, with updated nginx.org directive documentation.
- New plugin icon.

### Fixed

#### Conversions to Caddy and Traefik

- Locations nginx blocks no longer end up open. `allow`/`deny`, `limit_except`, `internal`, `satisfy`,
  `if (...) { return 403; }` and a `return` in the server are converted, including rules inherited from `server` or `http`.
- Regex deny rules such as `location ~ \.php$ { return 403; }` work in Caddy, and converted locations follow nginx's
  precedence.
- A regex that Caddy and Traefik cannot run becomes a `TODO` instead of a config that does not load.
- `proxy_pass http://backend/;` in a prefix location removes the prefix.
- Redirects keep their status and regex captures. A redirect with a variable that cannot be resolved becomes a `TODO`.
- Traefik routes that combine middleware types, such as `add_header` with `gzip`, no longer answer 404.

#### Rename, refactorings and formatting

- Renaming an upstream also updates names that reach a `*_pass` through `set`, `map`, `geo` or `split_clients`. If a
  name is built from parts, such as `http://app_$color`, the rename is refused.
- Inlining an include keeps the directives and comments on the same line. Extracting to an include moves only the
  selected lines and is offered only where nginx would load the new file. Both leave multi-line strings and Lua code
  unchanged.
- The HTTP to HTTPS redirect action is no longer offered in `stream` or `mail`, where nginx rejects the redirect.
- Reformat Code keeps the alignment of continuation lines, as in a multi-line `log_format`.

#### Kubernetes

- `HTTPRoute` drafts in the ingress-nginx Migration Report no longer send one host to the backend of another. Named
  ports and `defaultBackend` are resolved, and comments list what each draft does not translate.
- A Gateway API wildcard hostname such as `*.example.com` covers names with more than one extra label, such as
  `foo.test.example.com`.
- A Gateway API TLS listener with `tls.options` and no `certificateRefs` gets a warning instead of an error.

## 0.4.7 - 2026-12-20

- The language server no longer exits when a config references a path the user cannot read (for example
  `ssl_certificate_key /etc/ssl/private/ssl-cert-snakeoil.key` or a file under `/etc/letsencrypt/live` on the
  server). Unreadable paths are treated as not found, so diagnostics keep coming for every open file.
- Accept argument counts nginx accepts but nginx.org does not document: `stub_status on;`, `perl Minify::handler;`,
  `perl_set $v 'sub { ... }';`, `geoip_country|city|org file utf8;` and `tunnel_bind address transparent;`. Accept
  `proxy on;` inside `mail {}` (ngx_mail_proxy_module) instead of "Allowed in: mgmt".
- Bundle NGINX Config language server and grammar 0.10.8.

## 0.4.6 - 2026-12-19

- Fold `# region` / `# endregion` comment markers. The language server now returns them as folding ranges next to
  block and comment folds; markers nest, and unmatched or trailing markers are ignored.
- Bundle NGINX Config language server and grammar 0.10.6.

## 0.4.5 - 2026-12-18

- Report CVE-2026-141132 only when `underscores_in_headers on` is combined with `fastcgi_pass`, `scgi_pass` or
  `uwsgi_pass`, and CVE-2026-141133 only on a `root` or `alias` whose path contains variables, instead of listing
  both as affecting every config.
- Bundle NGINX Config language server and grammar 0.10.5.

## 0.4.4 - 2026-12-17

- Rename the JetBrains Marketplace listing from NGINX Config (GMM) to NGINX Configuration Linter (GMM) and rewrite
  the first line of the description. The plugin ID (`net.gmmhub.nginx`) and all features are unchanged.

## 0.4.3 - 2026-12-17

- Harden OpenResty `*_by_lua_block` support across `ngx_http_lua_module` and `ngx_stream_lua_module`: context, block
  and argument validation, hover documentation and completion, variable definitions for `set_by_lua_block` /
  `set_by_lua` / `set_by_lua_file`, CRLF/`\z`/long-bracket Lua scanning, formatter preservation, and suppressed nginx
  signature help inside embedded Lua blocks.
- Highlight `set_by_lua_block $var { ... }` (and `${var}`) and Allman-style `*_by_lua_block` blocks with `{` on the
  next line using the embedded Lua grammar.
- Bundle NGINX Config language server and grammar 0.10.3.

## 0.4.2 - 2026-12-16

- Recognize Kubernetes Gateway API YAML manifests when `apiVersion` or `kind` has an inline YAML comment or quoted
  value, and recognize `---` / `...` document boundaries with comments so separate documents do not mix discriminators.
- Bundle NGINX Config language server 0.10.2.

## 0.4.1 - 2026-12-13

- Keep the Lua highlighting of a `*_by_lua_block` until its own closing brace: the `}` that ends a multi-line Lua
  table no longer closes the block, so the rest of the Lua code and the nginx directives after it are highlighted
  correctly. One-line blocks such as `content_by_lua_block { ngx.say("hi") }` now close too.
- Bundle NGINX Config language server and grammar 0.10.1.

## 0.4.0 - 2026-12-13

- Add *Help | NGINX Config (GMM): Star on GitHub / Report Issue*, which opens the repository, the issue form or
  GitHub Discussions in the browser.
- Add an occasional request to rate the plugin or star it on GitHub: only after five days with a validated file, a
  passing `nginx -t`, a conversion or a migration report, at least two weeks after the first, never in the first
  session, at most twice, with *Later* (30 days) and *Don't ask again*. No telemetry and no network requests.
- Point the vendor link to the GitHub repository and add a "How it compares" section to the README.
- Run the Plugin Verifier against IntelliJ IDEA 2026.3.1 (263.8311.190) instead of the 263.8311.30 preview.

## 0.3.0 - 2026-12-11

- Add *Tools | NGINX | ingress-nginx Migration Report*, as in the VS Code extension: a Markdown report of the
  project's ingress-nginx annotations and resources with their Gateway API, Traefik, F5 NGINX Ingress and HAProxy
  equivalents, risky snippets, an ingress2gateway command, validated HTTPRoute drafts and a cutover checklist,
  built by the bundled language server.
- Bundle NGINX Config language server 0.9.0.

## 0.2.4 - 2026-12-11

- Bundle NGINX Config language server 0.8.3: Ansible/Jinja templates (`*.conf.j2`, `nginx.conf.j2`, `*.nginx.j2`)
  without false diagnostics, a clear error and quick fix for regular expressions with unquoted `{n,m}` quantifiers,
  and the njs 1.0.3 directive catalog (`js_fetch_conf_command`, new `js_fetch_protocols` default).
- Recognize `nginx*.conf.j2` and `*.nginx.j2` by name, and `*.conf.j2` templates whose content looks like nginx.

## 0.2.3 - 2026-12-11

- Bundle NGINX Config language server 0.8.2.
- Fail a weekly CI check when Open VSX has a newer `gmm-nginx-vscode` than the bundled server.

## 0.2.2 - 2026-12-09

- Add seven tested examples for validation, TLS/security lint, certificate checks, proxy conversions, ingress-nginx migration and Gateway API validation.
- Add install-channel, compatibility and troubleshooting guidance plus complete community health files.
- Generate the README settings table from the Kotlin settings model and check it in CI.

## 0.2.1 - 2026-12-09

- Bundle NGINX Config language server 0.8.1, including Node 22 X.509 compatibility and six new nginx.org advisories.
- Exercise 139 revision-pinned nginx configs and Kubernetes manifests through the bundled language server in CI,
  with sub-second startup and 5,001-line diagnostic budgets.
- Verify the plugin against IntelliJ IDEA 2026.1.4, 2026.2.3, 2026.3, the latest public 2026.3 preview and
  PyCharm 2026.3.1, plus Windows and macOS smoke builds.
- Replace eight deprecated API usages and six compiler-generated experimental API usages reported by Plugin Verifier.
- Replace the moved Mozilla SSL Configuration Generator link and names with TLSRef.

## 0.2.0 - 2026-12-07

- Bundle NGINX Config language server 0.7.0.
- Add ingress-nginx annotation documentation, completion, validation, risky-snippet lint and migration guidance for Kubernetes Ingress and Helm values YAML.
- Add Kubernetes Gateway API v1/v1beta1 completion, official-CRD hover and workspace validation for Gateways, routes, Services, ReferenceGrants, filters and TLS certificates.
- Add side-by-side conversion of NGINX servers to Caddyfile or Traefik dynamic YAML, preserving unsupported directives as `TODO` comments.

## 0.1.0 - 2026-12-05

- Publish the first Marketplace release with NGINX validation, security and TLS lint, CVE and certificate insights, completion, navigation, refactorings and formatting.
- Add NGINX file detection and syntax highlighting, 48 live templates, local and Docker-based `nginx -t`, log following, project settings and CertView integration.
