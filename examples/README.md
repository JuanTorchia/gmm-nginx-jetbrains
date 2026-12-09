# NGINX Config examples

Open this directory as a project with **NGINX Config (GMM)** installed. Each file is small and commented so a specific editor feature is easy to inspect.

| Example | What it demonstrates |
|---|---|
| [`production-ready.conf`](production-ready.conf) | Completion, hover, navigation, formatting and a clean baseline |
| [`diagnostics.conf`](diagnostics.conf) | Directive and `proxy_pass` diagnostics |
| [`tls-security.conf`](tls-security.conf) | TLS/security lint with quick fixes |
| [`certificate-checks.conf`](certificate-checks.conf) | Certificate/key path diagnostics |
| [`proxy-conversion.conf`](proxy-conversion.conf) | Caddy and Traefik conversion actions |
| [`ingress-nginx.yaml`](ingress-nginx.yaml) | ingress-nginx retirement and migration guidance |
| [`gateway-api.yaml`](gateway-api.yaml) | Gateway API listener validation |

CI opens every file through the bundled language server and asserts representative diagnostics. The deliberately broken examples must not be copied unchanged into production.
