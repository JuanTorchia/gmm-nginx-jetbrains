# Contributing

Thanks for helping improve NGINX Configuration Linter (GMM).

Search [issues](https://github.com/JuanTorchia/gmm-nginx-jetbrains/issues) and [discussions](https://github.com/JuanTorchia/gmm-nginx-jetbrains/discussions) first. Use Discussions for setup/configuration questions. A bug report should include the plugin version, IDE/build, OS, Node.js and nginx versions, and the smallest sanitized configuration. Never attach private keys or production configuration; report vulnerabilities through [SECURITY.md](SECURITY.md).

Requirements: JDK 21 and Node.js 24.

```bash
./gradlew test corpusTest
./gradlew buildPlugin
```

Use `./gradlew runIde` for manual checks. Add focused tests, update the changelog, keep public documentation in English and use imperative Conventional Commit messages.

Merging does not publish the plugin. Maintainers follow [RELEASE_POLICY.md](RELEASE_POLICY.md) when selecting and
validating a release candidate.
