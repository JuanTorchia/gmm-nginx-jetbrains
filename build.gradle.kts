import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.PrepareSandboxTask
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import java.net.URI
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

// Security alignment of build-only dependencies; plugin runtime libraries are unchanged.
buildscript {
    dependencies {
        classpath(platform("com.fasterxml.jackson:jackson-bom:2.23.0"))
        classpath("org.jsoup:jsoup:1.24.1")
    }
}

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
}

group = "net.gmmhub"
version = project.findProperty("pluginVersion")?.toString() ?: "0.4.1"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea("2026.1.4")
        bundledPlugin("org.jetbrains.plugins.textmate")
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation("junit:junit:4.13.2")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

// The language server and grammar come from a released gmm-nginx-vscode VSIX (Open VSX),
// pinned by version and SHA-256 in gradle.properties. See README "Bundled language server" to bump it.
val nginxServerVersion = providers.gradleProperty("nginxServerVersion").get()
val nginxServerSha256 = providers.gradleProperty("nginxServerSha256").get()
val nginxServerVsix = layout.buildDirectory.file("nginx-server/gmm-nginx-vscode-$nginxServerVersion.vsix")
val nginxServerDir = layout.buildDirectory.dir("nginx-server/extension")

val downloadLanguageServer = tasks.register("downloadLanguageServer") {
    group = "build"
    description = "Downloads the pinned gmm-nginx-vscode VSIX and checks its SHA-256."
    val version = nginxServerVersion
    val expectedSha256 = nginxServerSha256
    val vsix = nginxServerVsix
    inputs.property("version", version)
    inputs.property("sha256", expectedSha256)
    outputs.file(vsix)

    doLast {
        val target = vsix.get().asFile
        val url = "https://open-vsx.org/api/gmm/gmm-nginx-vscode/$version/file/gmm.gmm-nginx-vscode-$version.vsix"
        target.parentFile.mkdirs()
        URI(url).toURL().openStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        val actual = MessageDigest.getInstance("SHA-256").digest(target.readBytes()).joinToString("") { "%02x".format(it) }
        if (actual != expectedSha256) {
            target.delete()
            throw GradleException("SHA-256 mismatch for $url: expected $expectedSha256, got $actual")
        }
    }
}

val extractLanguageServer = tasks.register<Sync>("extractLanguageServer") {
    group = "build"
    description = "Extracts server.js, the TextMate grammar and the language configuration from the pinned VSIX."
    from(zipTree(downloadLanguageServer.map { nginxServerVsix.get() })) {
        include(
            "extension/server/out/server.js",
            "extension/syntaxes/nginx.tmLanguage.json",
            "extension/language-configuration.json",
        )
        eachFile { path = path.removePrefix("extension/") }
        includeEmptyDirs = false
    }
    into(nginxServerDir)
}

val fetchNginxCorpus = tasks.register<Exec>("fetchNginxCorpus") {
    group = "verification"
    description = "Fetches 50-200 pinned public nginx and Kubernetes corpus files."
    inputs.file(layout.projectDirectory.file("test/corpus/sources.json"))
    inputs.file(layout.projectDirectory.file("scripts/fetch-nginx-corpus.cjs"))
    outputs.file(layout.projectDirectory.file(".cache/nginx-corpus/manifest.json"))
    commandLine("node", layout.projectDirectory.file("scripts/fetch-nginx-corpus.cjs").asFile.absolutePath)
}

val corpusTest = tasks.register<Exec>("corpusTest") {
    group = "verification"
    description = "Runs the bundled language server over the pinned real-world corpus."
    dependsOn(extractLanguageServer, fetchNginxCorpus)
    inputs.file(layout.projectDirectory.file("scripts/test-nginx-corpus.cjs"))
    inputs.dir(layout.projectDirectory.dir("examples"))
    inputs.file(layout.projectDirectory.file(".cache/nginx-corpus/manifest.json"))
    inputs.file(nginxServerDir.map { it.file("server/out/server.js") })
    commandLine("node", layout.projectDirectory.file("scripts/test-nginx-corpus.cjs").asFile.absolutePath)
}

val docsCheck = tasks.register<Exec>("docsCheck") {
    group = "verification"
    description = "Checks that generated README documentation is current."
    inputs.file(layout.projectDirectory.file("README.md"))
    inputs.file(layout.projectDirectory.file("src/main/kotlin/net/gmmhub/nginx/NginxSettings.kt"))
    inputs.file(layout.projectDirectory.file("scripts/generate-readme-settings.cjs"))
    commandLine("node", layout.projectDirectory.file("scripts/generate-readme-settings.cjs").asFile.absolutePath, "--check")
}

tasks {
    check {
        dependsOn(corpusTest, docsCheck)
    }

    withType<JavaCompile>().configureEach {
        sourceCompatibility = "21"
        targetCompatibility = "21"
    }

    withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
            jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
            apiVersion.set(KotlinVersion.KOTLIN_2_3)
            languageVersion.set(KotlinVersion.KOTLIN_2_3)
        }
    }

    withType<PrepareSandboxTask>().configureEach {
        dependsOn(extractLanguageServer)
        val pluginDir = intellijPlatform.projectName.get()
        from(nginxServerDir.map { it.file("server/out/server.js") }) {
            into("$pluginDir/language-server")
        }
        from(nginxServerDir.map { it.file("syntaxes/nginx.tmLanguage.json") }) {
            into("$pluginDir/textmate/nginx/syntaxes")
        }
        from(nginxServerDir.map { it.file("language-configuration.json") }) {
            into("$pluginDir/textmate/nginx")
        }
        from(layout.projectDirectory.file("src/main/textmate/package.json")) {
            into("$pluginDir/textmate/nginx")
        }
    }

    // Keep concurrent repository verifier runs from deleting each other's extracted plugin directory.
    withType<VerifyPluginTask>().configureEach {
        jvmArgs("-Dplugin.verifier.home.dir=${layout.buildDirectory.dir("plugin-verifier-home").get().asFile.absolutePath}")
    }

    runIde {
        argumentProviders += CommandLineArgumentProvider {
            listOf(layout.projectDirectory.dir("demo").asFile.absolutePath)
        }
        jvmArgumentProviders += CommandLineArgumentProvider {
            listOf(
                "-Didea.trust.all.projects=true",
                "-Djb.consents.confirmation.enabled=false",
                "-Djb.privacy.policy.text=<!--999.999-->",
                "-Dide.show.tips.on.startup.default.value=false",
            )
        }
    }
}

intellijPlatform {
    buildSearchableOptions = false

    pluginConfiguration {
        ideaVersion {
            sinceBuild = "261.26222"
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            // -PverifierLocalIdes=/path/a,/path/b reuses already extracted IDEs (saves several GB per IDE).
            val localIdes = providers.gradleProperty("verifierLocalIdes").orNull
            if (localIdes != null) {
                localIdes.split(",").forEach { local(file(it.trim())) }
            } else {
                create(IntelliJPlatformType.IntellijIdea, "2026.1.4")
                create(IntelliJPlatformType.IntellijIdea, "2026.2.3")
                create(IntelliJPlatformType.IntellijIdea, "2026.3")
                // 2026.3.1, latest stable as of 2026-12-13; keep an explicit build for reproducible verification.
                create(IntelliJPlatformType.IntellijIdea, "263.8311.190")
                create(IntelliJPlatformType.PyCharm, "2026.3.1")
            }
        }
    }

    signing {
        certificateChain = System.getenv("CERTIFICATE_CHAIN")
        privateKey = System.getenv("PRIVATE_KEY")
        password = System.getenv("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = System.getenv("PUBLISH_TOKEN")
    }
}

intellijPlatformTesting.runIde.register("runPyCharm") {
    type = IntelliJPlatformType.PyCharm
    version = "2026.1.4"
    task {
        argumentProviders += CommandLineArgumentProvider {
            listOf(layout.projectDirectory.dir("demo").asFile.absolutePath)
        }
        jvmArgumentProviders += CommandLineArgumentProvider {
            listOf(
                "-Didea.trust.all.projects=true",
                "-Djb.consents.confirmation.enabled=false",
                "-Djb.privacy.policy.text=<!--999.999-->",
            )
        }
    }
}
