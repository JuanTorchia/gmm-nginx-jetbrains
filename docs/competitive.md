# Competitive analysis: nginx plugins for JetBrains IDEs

Researched on 2026-12-05 from the JetBrains Marketplace API, the meanmail.dev product page and the free plugin's
GitHub README. Sources are listed at the end.

## The market

| Plugin | Vendor | Price | Downloads | Latest | Compatibility |
|---|---|---|---|---|---|
| [Nginx Configuration](https://plugins.jetbrains.com/plugin/15461-nginx-configuration) (15461) | meanmail | Free | 2.86M | 2026.5.0 (2026-12-02) | 2025.2+ |
| [Nginx Configuration Pro](https://plugins.jetbrains.com/plugin/18280-nginx-configuration-pro) (18280) | meanmail | Paid subscription (monthly or annual), 14-day trial; the amount is not exposed by the API | 274K | 202627.0 (2026-11-26) | 2025.2+ |
| **NGINX Config (GMM)** (this plugin) | GMM | Free, MIT | – | 0.1.0 | 2026.1.4+ (LSP API) |

The free plugin is a lexer/parser plugin with highlighting, basic completion, unknown-directive validation, include
navigation, structure view and folding. Everything that makes the config *correct* or *safe* is sold in Pro.

Review signals on the free plugin: freezes on edits (2026-06), "tons of features paywalled" and a recurring
analytics consent prompt (2026-04), requests for formatting, variable docs and more Lua blocks. Pro's single review
reports a parser false positive on `try_files $uri =404;`; most of Pro's changelog is parser false-positive fixes.

## What Pro charges for, and where we stand

Legend: **Yes** = covered free in 0.1.0 · **Partial** = covered in part · **Left out** = deliberately not done (see below).

### Security analysis

| Pro feature | GMM | Notes |
|---|---|---|
| Gixy-style audit: `alias` traversal | **Yes** | `sec-alias-traversal` |
| `if` is evil | **Yes** | `sec-if-in-location` |
| HSTS header | **Yes** | `tls-hsts-missing`, `tls-hsts-short-max-age` (with quick fix) |
| Weak SSL/TLS | **Yes** | 10 rules against the Mozilla intermediate/modern profile, with quick fixes |
| Version disclosure | **Yes** | `sec-server-tokens` |
| Header inheritance (`add_header` dropped in nested blocks) | **Yes** | `sec-add-header-inheritance` |
| Host header spoofing / SSRF via `$host` | **Yes** | `sec-host-spoofing` covers `proxy_pass http://$host` and redirects. A general SSRF/open-proxy rule for arbitrary variables needs data-flow analysis and is left out on purpose (false positives) |
| Origins / CORS validators, CORS wildcard with credentials | **Yes** | `sec-cors-credentials`: `*` or echoed `$http_origin` with credentials |
| Stale DNS cache (`proxy_pass` with a host name) | **Yes** | `sec-stale-dns` |
| `http2_misdirected_request` | **Left out** | Only relevant to a narrow connection-reuse case on shared certificates; not worth a rule |
| SSL certificate path existence | **Yes** | `missing-certificate` |
| `autoindex on` | **Yes** | `sec-autoindex` (whole `http`/`server`; a download `location` is fine) |
| HTTPS to HTTP downgrade | **Yes** | `sec-https-downgrade` |
| Security headers | **Partial** | Inheritance is checked and the `security-headers` live template adds them; a "missing CSP" rule is left out because most sites set it in the app, so it would fire everywhere |
| Unanchored regex locations | **Yes** | `sec-unanchored-regex` (not in Pro's list: we beat it here) |
| `allow` without `deny all`, no `default_server`, `valid_referers none`, `add_header Content-Type` | **Yes** | Not in Pro's published list |
| ReDoS detection in regexes | **Yes** | `sec-redos`: nested quantifiers and overlapping alternatives in `location`, `if`, `rewrite`, `map`, `server_name`, `valid_referers` |
| CVE advisor for the target nginx version | **Yes** | `sec-cve`: all nginx.org advisories (regenerated weekly), version from `nginx -v` or the settings, reported on the directive that enables the vulnerable feature |
| Session-cookie scope, `proxy_pass` URL normalization | **Left out** | Cookie scope is set by the application, not nginx; URL normalization depends on the backend and is mostly intentional |
| Unused upstream | **Yes** | `unused-upstream` hint in self-contained configs |
| Deprecated directives, circular include, conflicting locations, performance audit | **Partial** | Unknown and removed directives are reported by validation; the rest is left out for now (low value, many false positives without the full include tree) |
| Certificate insights: expiry, key mismatch, SAN mismatch, chain order | **Yes** | Not in Pro at all: we beat it here |
| Suppress a finding on one line | **Yes** | `# gmm-lint-disable-next-line <rule>` and an Alt+Enter fix |

### Errors before production

| Pro feature | GMM | Notes |
|---|---|---|
| `nginx -t` with a local binary, clickable error location | **Yes** | *Tools \| NGINX \| Test Configuration (nginx -t)*, editor and project view context menus |
| `nginx -t` inside a running Docker container / compose service | **Yes** | Docker image with the config mounted read-only, or `docker exec` in a running container (compose services are containers too) |
| Operations tool window: error log, access log, modules | **Partial** | *Follow nginx Log…* tails `error_log`/`access_log` files or a container's output; a modules tab is left out (`nginx -V` output is in Test Configuration's terminal when needed) |
| Inspection target nginx version | **Yes** | *nginx version* setting, or `nginx -v` |

### Completion and documentation

| Pro feature | GMM | Notes |
|---|---|---|
| Context-aware completion | **Yes** | 841 directives of nginx and its official modules (Pro claims 1090+, counting third-party modules) |
| Value completion (`on`/`off` …) | **Yes** | Choices from the catalog; upstream names after `*_pass` |
| `@named` location completion | **Yes** | After `@` |
| Quick documentation for directives with nginx.org link | **Yes** | Hover with syntax, default, contexts, module, version, NGINX Plus badge |
| Quick documentation for variables (`$bytes_sent` …) | **Yes** | All 258 embedded variables from nginx.org, plus where your own are set; completion after `$` |
| Parameter Info and inlay hints for arguments | **Yes** | From the nginx.org syntax |

### Navigation and refactoring

| Pro feature | GMM | Notes |
|---|---|---|
| Go to Definition | **Yes** | Upstreams (same file or workspace), `@named` locations, `include` files and globs |
| Breadcrumbs, structure view, Go to Symbol in file | **Yes** | From document symbols |
| Find Usages, Rename (upstreams, variables, named locations) | **Yes** | Upstreams and variables across workspace files; built-in variables are protected |
| Safe Delete | **Left out** | Find Usages plus the `unused-upstream` hint cover it |
| Call hierarchy, gutter reference counts | **Left out** | nginx configs have no call graph; low value |

### Intentions and templates

| Pro feature | GMM | Notes |
|---|---|---|
| 30+ live templates | **Yes** | 48 live templates (beats Pro) |
| Intentions: extract/inline include, IPv6 listen, add SSL redirect | **Yes** | Refactorings from the language server |
| Intentions: optimize static files, move/copy server block | **Left out** | The `static-cache` live template covers the first; moving blocks is plain editing |
| Quick fixes for findings | **Yes** | TLS fixes from the server, plus ignore directive / disable rule / suppress on line from the plugin |
| Postfix completion, Surround With, sort intentions, spellchecking | **Left out** | Low value for config files; the IDE spellchecker already checks comments |

### Formatting and appearance

| Pro feature | GMM | Notes |
|---|---|---|
| Reformat Code | **Yes** | Free here (Pro-only in meanmail's plugins); never joins or deletes lines |
| Column alignment in `map`, `geo`, `types` | **Yes** | Also `split_clients`; setting to turn it off |
| Customizable colors | **Partial** | TextMate scopes follow the IDE color scheme; no nginx-specific color page |

### Beyond standard nginx

| Pro feature | GMM | Notes |
|---|---|---|
| Custom directive definitions shared with the team | **Yes** | *Ignored directives* for this project in `.idea/gmm-nginx.xml`, plus an Alt+Enter fix on unknown directives |
| Docker `*.conf.template` with `${VAR}` | **Yes** | Detected and highlighted; placeholders are not reported; TLS lint skips envsubst values |
| OpenResty/Lua, headers-more, Brotli, GeoIP2, VTS, ModSecurity directives | **Yes** | Always known; Lua blocks are skipped verbatim |
| Lua syntax errors, Lua fragment editing | **Left out** | Needs a Lua parser; OpenResty users usually have a Lua plugin. Lua blocks are highlighted and skipped safely |
| CertView integration | **Yes** | *Open in CertView* above certificate directives when CertView X.509 is installed (unique to us) |

## Summary

Everything Pro sells that a config editor needs is free here: security lint (gixy rules plus CORS, downgrade,
stale DNS, autoindex, ReDoS), a CVE advisor, TLS lint with quick fixes, `nginx -t` locally or in Docker, log
following, context-aware completion, directive and variable documentation, Parameter Info and inlay hints, Find
Usages and Rename, refactorings, a formatter with value alignment, live templates, team-shared custom directives,
Docker templates and third-party module directives. On top of that we ship certificate insights and CertView
integration, which neither meanmail plugin has.

## Left out, and why

- General SSRF / open-proxy detection through variables: needs data-flow analysis; would be noisy.
- `http2_misdirected_request`, session-cookie scope, `proxy_pass` URL normalization: narrow or application-side.
- Missing-CSP rule, circular include, conflicting locations, performance audit: high false-positive rate without
  the full include tree; low value.
- Safe Delete, call hierarchy, gutter reference counts, postfix completion, Surround With, sort intentions,
  move/copy server block: little value in config files.
- Lua syntax errors and Lua fragment editing: needs a Lua parser; Lua stays highlighted and safely skipped.
- Modules tab of an operations window: `nginx -V` is one terminal command away.

## Sources

- https://plugins.jetbrains.com/api/plugins/18280 and `/updates`, `/comments`
- https://plugins.jetbrains.com/api/plugins/15461 and `/updates`, `/comments`
- https://meanmail.dev/nginx-pro (Free vs Pro table)
- https://github.com/meanmail-dev/nginx-intellij-plugin (README)
- https://github.com/JuanTorchia/gmm-nginx-vscode (README, language server 0.3.0)
