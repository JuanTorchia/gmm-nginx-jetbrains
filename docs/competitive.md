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

Legend: **Yes** = covered free in 0.1.0 · **Partial** = covered in part · **Gap** = not yet.

### Security analysis

| Pro feature | GMM | Notes |
|---|---|---|
| Gixy-style audit: `alias` traversal | **Yes** | `sec-alias-traversal` |
| `if` is evil | **Yes** | `sec-if-in-location` |
| HSTS header | **Yes** | `tls-hsts-missing`, `tls-hsts-short-max-age` (with quick fix) |
| Weak SSL/TLS | **Yes** | 10 rules against the Mozilla intermediate/modern profile, with quick fixes |
| Version disclosure | **Yes** | `sec-server-tokens` |
| Header inheritance (`add_header` dropped in nested blocks) | **Yes** | `sec-add-header-inheritance` |
| Host header spoofing / SSRF via `$host` | **Partial** | `sec-host-spoofing` covers `proxy_pass http://$host` and redirects; no general SSRF/open-proxy rule |
| Origins / CORS validators, CORS wildcard with credentials | **Gap** | Needs a server rule |
| `http2_misdirected_request`, stale DNS cache (`proxy_pass` with hostname and no `resolver`) | **Gap** | Needs server rules |
| SSL certificate path existence | **Yes** | `missing-certificate` |
| `autoindex on` | **Gap** | Trivial server rule |
| HTTPS to HTTP downgrade | **Gap** | Needs a server rule |
| Security headers | **Partial** | Inheritance is checked; no "missing CSP / X-Content-Type-Options" rule (the `security-headers` live template adds them) |
| Unanchored regex locations | **Yes** | `sec-unanchored-regex` (not in Pro's list: we beat it here) |
| `allow` without `deny all`, no `default_server`, `valid_referers none`, `add_header Content-Type` | **Yes** | Not in Pro's published list |
| ReDoS detection in regexes | **Gap** | Needs a server rule |
| CVE advisor for the target nginx version | **Gap** | Needs an nginx version setting and a CVE table in the server |
| Session-cookie scope, `proxy_pass` URL normalization | **Gap** | Needs server rules |
| Deprecated directives, unused upstream, circular include, conflicting locations, performance audit | **Gap** | Needs server rules (the catalog already knows versions) |
| Certificate insights: expiry, key mismatch, SAN mismatch, chain order | **Yes** | Not in Pro at all: we beat it here |
| Suppress a finding on one line | **Yes** | `# gmm-lint-disable-next-line <rule>` and an Alt+Enter fix |

### Errors before production

| Pro feature | GMM | Notes |
|---|---|---|
| `nginx -t` with a local binary, clickable error location | **Yes** | *Tools \| NGINX \| Test Configuration (nginx -t)*, editor and project view context menus |
| `nginx -t` inside a running Docker container / compose service | **Gap** | IDE-side work in this plugin |
| Operations tool window: error log, access log, modules | **Gap** | IDE-side work; out of MVP scope |
| Inspection target nginx version | **Gap** | Comes with the CVE advisor |

### Completion and documentation

| Pro feature | GMM | Notes |
|---|---|---|
| Context-aware completion | **Yes** | 841 directives of nginx and its official modules (Pro claims 1090+, counting third-party modules) |
| Value completion (`on`/`off` …) | **Yes** | Choices from the catalog; upstream names after `*_pass` |
| `@named` location completion | **Partial** | Navigation works; completion does not list named locations |
| Quick documentation for directives with nginx.org link | **Yes** | Hover with syntax, default, contexts, module, version, NGINX Plus badge |
| Quick documentation for variables (`$bytes_sent` …) | **Gap** | The server catalog has directives only |
| Parameter Info and inlay hints for arguments | **Gap** | Server has no signature help or inlay hints |

### Navigation and refactoring

| Pro feature | GMM | Notes |
|---|---|---|
| Go to Definition | **Yes** | Upstreams (same file or workspace), `@named` locations, `include` files and globs |
| Breadcrumbs, structure view, Go to Symbol in file | **Yes** | From document symbols |
| Find Usages, Rename (upstreams, variables, named locations), Safe Delete | **Gap** | Server has no references/rename yet (`navigation/references.ts` exists internally) |
| Call hierarchy, gutter reference counts | **Gap** | Same |

### Intentions and templates

| Pro feature | GMM | Notes |
|---|---|---|
| 30+ live templates | **Yes** | 48 live templates (beats Pro) |
| Intentions: extract/inline include, IPv6 listen, add SSL redirect, optimize static files, move server block | **Gap** | Server code actions are quick fixes only; `redirect-https`, `static-cache`, `server-ssl` templates cover part of it |
| Quick fixes for findings | **Yes** | TLS fixes from the server, plus ignore directive / disable rule / suppress on line from the plugin |
| Postfix completion, Surround With, sort intentions, spellchecking | **Gap** | Low value |

### Formatting and appearance

| Pro feature | GMM | Notes |
|---|---|---|
| Reformat Code | **Yes** | Free here (Pro-only in meanmail's plugins); never joins or deletes lines |
| Column alignment in `map`, `geo`, `types` | **Gap** | Server formatter only re-indents |
| Customizable colors | **Partial** | TextMate scopes follow the IDE color scheme; no nginx-specific color page |

### Beyond standard nginx

| Pro feature | GMM | Notes |
|---|---|---|
| Custom directive definitions shared with the team | **Yes** | *Ignored directives* for this project in `.idea/gmm-nginx.xml`, plus an Alt+Enter fix on unknown directives |
| Docker `*.conf.template` with `${VAR}` | **Yes** | Detected and highlighted; placeholders are not reported; TLS lint skips envsubst values |
| OpenResty/Lua, headers-more, Brotli, GeoIP2, VTS, ModSecurity directives | **Yes** | Always known; Lua blocks are skipped verbatim |
| Lua syntax errors, Lua fragment editing | **Gap** | Lua is highlighted by the grammar only |
| CertView integration | **Yes** | *Open in CertView* above certificate directives when CertView X.509 is installed (unique to us) |

## Summary

Free in GMM today, paid in Pro: security lint (the core gixy rules), TLS lint with quick fixes, `nginx -t`,
context-aware completion, directive documentation, formatting, go to definition, breadcrumbs, live templates,
team-shared custom directives, Docker templates and third-party module directives. On top of that we ship
certificate insights and CertView integration, which neither meanmail plugin has.

## Gaps we cannot close in this plugin today

All of these need work in the shared language server
([gmm-nginx-vscode](https://github.com/JuanTorchia/gmm-nginx-vscode)), which then reaches VS Code and JetBrains at
once, or are IDE-side features beyond the MVP:

1. **Language server rules**: `autoindex on`, CORS wildcard with credentials, HTTPS-to-HTTP downgrade,
   stale DNS (`proxy_pass` hostname without `resolver`), `http2_misdirected_request`, missing security headers,
   ReDoS in regexes, unused upstream, circular include, conflicting locations, deprecated directives.
   Cheapest first: `autoindex`, CORS, stale DNS, unused upstream.
2. **CVE advisor**: an nginx version setting plus a CVE table keyed by version.
3. **Find Usages / Rename / Safe Delete** for upstreams, variables and named locations: `references` and `rename`
   in the server.
4. **Variable documentation** and named-location completion: a variables catalog in the server.
5. **Parameter Info / inlay hints**: signature help in the server.
6. **Refactoring intentions** (extract/inline include, IPv6 listen, SSL redirect): server code actions.
7. **Column alignment** in `map`/`geo`/`types` in the formatter.
8. **IDE-side**: `nginx -t` in Docker containers, an operations tool window with logs and modules, Lua editing.

## Sources

- https://plugins.jetbrains.com/api/plugins/18280 and `/updates`, `/comments`
- https://plugins.jetbrains.com/api/plugins/15461 and `/updates`, `/comments`
- https://meanmail.dev/nginx-pro (Free vs Pro table)
- https://github.com/meanmail-dev/nginx-intellij-plugin (README)
- https://github.com/JuanTorchia/gmm-nginx-vscode (README, language server 0.3.0)
