package net.gmmhub.nginx

import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

class NginxFilesTest : BasePlatformTestCase() {
    private lateinit var root: File

    override fun setUp() {
        super.setUp()
        root = FileUtil.createTempDirectory("nginx-files", null)
    }

    override fun tearDown() {
        try {
            FileUtil.delete(root)
        } finally {
            super.tearDown()
        }
    }

    private fun localFile(path: String, text: String): VirtualFile {
        val file = File(root, path)
        file.parentFile.mkdirs()
        file.writeText(text)
        return LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)!!
    }

    fun `test recognizes files by name`() {
        assertTrue(NginxFiles.isNginxConfig(localFile("nginx.conf", "# empty\n")))
        assertTrue(NginxFiles.isNginxConfig(localFile("snippets/fastcgi_params", "# empty\n")))
    }

    fun `test recognizes nginx files in nginx locations`() {
        assertTrue(NginxFiles.isNginxConfig(localFile("sites-available/example.com", "server {\n    listen 80;\n}\n")))
        assertTrue(NginxFiles.isNginxConfig(localFile("conf.d/app.conf", "upstream app {\n    server 127.0.0.1:3000;\n}\n")))
        assertTrue(NginxFiles.isNginxConfig(localFile("templates/default.conf.template", "server {\n    listen \${PORT};\n    root /srv;\n}\n")))
        assertTrue(NginxFiles.isNginxConfig(localFile("roles/web/templates/vhost.conf.j2", "{% if tls %}\nserver {\n    listen {{ port }};\n}\n{% endif %}\n")))
        assertFalse(NginxFiles.isNginxConfig(localFile("roles/cache/templates/redis.conf.j2", "port {{ redis_port }}\nmaxmemory 256mb\n")))
    }

    fun `test recognizes generic conf files by content`() {
        assertTrue(NginxFiles.isNginxConfig(localFile("deploy/site.conf", "server {\n    listen 443 ssl;\n    server_name a.test;\n}\n")))
    }

    fun `test leaves other files alone`() {
        assertFalse(NginxFiles.isNginxConfig(localFile("sites-available/000-default.conf", "<VirtualHost *:80>\n</VirtualHost>\n")))
        assertFalse(NginxFiles.isNginxConfig(localFile("conf.d/www.conf", "[www]\nlisten = 127.0.0.1:9000\n")))
        assertFalse(NginxFiles.isNginxConfig(localFile("notes.txt", "server {\n    listen 80;\n}\n")))
    }

    fun `test routes ingress nginx yaml to the language server`() {
        val ingress = localFile(
            "deploy/ingress.yaml",
            """
                apiVersion: networking.k8s.io/v1
                kind: Ingress
                metadata:
                  annotations:
                    nginx.ingress.kubernetes.io/rewrite-target: "/"
                spec:
                  ingressClassName: nginx
            """.trimIndent(),
        )
        assertTrue(NginxFiles.isIngressNginxYaml(ingress))
        assertTrue(NginxFiles.isLanguageServerFile(ingress))
        assertFalse(NginxFiles.isNginxConfig(ingress))
    }

    fun `test routes ingress class only and Helm values yaml`() {
        assertTrue(NginxFiles.isIngressNginxYaml(localFile(
            "class-only.yml",
            "apiVersion: v1\nkind: Service\n---\napiVersion: networking.k8s.io/v1\nkind: Ingress\nspec:\n  ingressClassName: nginx\n",
        )))
        assertTrue(NginxFiles.isIngressNginxYaml(localFile(
            "chart/values.yaml",
            "ingress:\n  annotations:\n    nginx.ingress.kubernetes.io/proxy-body-size: 16m\n",
        )))
    }

    fun `test routes Gateway API yaml to the language server`() {
        val variants = listOf(
            "apiVersion: gateway.networking.k8s.io/v1\nkind: Gateway\n",
            "apiVersion: gateway.networking.k8s.io/v1 # stable API\nkind: Gateway\n",
            "apiVersion: gateway.networking.k8s.io/v1\nkind: Gateway # edge entry point\n",
            "apiVersion: gateway.networking.k8s.io/v1 # stable API\nkind: Gateway # edge entry point\n",
            "apiVersion: \"gateway.networking.k8s.io/v1\" # stable API\nkind: 'Gateway' # edge entry point\n",
        )
        variants.forEachIndexed { index, text ->
            val gateway = localFile("deploy/gateway-$index.yaml", text)
            assertTrue(NginxFiles.isIngressNginxYaml(gateway))
            assertTrue(NginxFiles.isLanguageServerFile(gateway))
        }
        val separated = localFile(
            "deploy/separated.yaml",
            "apiVersion: v1\nkind: Service\n---\t# next document\napiVersion: gateway.networking.k8s.io/v1 # stable API\nkind: Gateway # edge entry point\n",
        )
        assertTrue(NginxFiles.isIngressNginxYaml(separated))
        listOf(
            "# apiVersion: gateway.networking.k8s.io/v1\n# kind: Gateway\n",
            "apiVersion: example.io/v1 # gateway.networking.k8s.io/v1\nkind: Gateway\n",
            "apiVersion: gateway.networking.k8s.io/v1#not-a-comment\nkind: Gateway\n",
            "apiVersion:gateway.networking.k8s.io/v1\nkind:Gateway\n",
            "apiVersion: \"gateway.networking.k8s.io/v1 # not a comment\"\nkind: Gateway\n",
            "apiVersion: gateway.networking.k8s.io/v1\n---\t# next document\nkind: Gateway\n",
        ).forEachIndexed { index, text ->
            assertFalse(NginxFiles.isIngressNginxYaml(localFile("deploy/not-gateway-$index.yaml", text)))
        }
    }

    fun `test leaves non ingress yaml and embedded manifests alone`() {
        assertFalse(NginxFiles.isLanguageServerFile(localFile(
            "deploy/service.yaml",
            "apiVersion: v1\nkind: Service\nmetadata:\n  annotations:\n    nginx.ingress.kubernetes.io/rewrite-target: /\n",
        )))
        assertFalse(NginxFiles.isLanguageServerFile(localFile(
            "deploy/config-map.yaml",
            "apiVersion: v1\nkind: ConfigMap\ndata:\n  manifest: |\n    ---\n    apiVersion: networking.k8s.io/v1\n    kind: Ingress\n    nginx.ingress.kubernetes.io/rewrite-target: /\n",
        )))
    }

    fun `test redetects after the file changes`() {
        val file = localFile("deploy/edge.conf", "[metadata]\n")
        assertFalse(NginxFiles.isNginxConfig(file))
        File(file.path).writeText("http {\n}\n")
        file.refresh(false, false)
        assertTrue(NginxFiles.isNginxConfig(file))

        val yaml = localFile("deploy/ingress.yaml", "apiVersion: v1\nkind: Service\n")
        assertFalse(NginxFiles.isIngressNginxYaml(yaml))
        File(yaml.path).writeText(
            "apiVersion: networking.k8s.io/v1\nkind: Ingress\nspec:\n  ingressClassName: nginx\n",
        )
        yaml.refresh(false, false)
        assertTrue(NginxFiles.isIngressNginxYaml(yaml))
    }

    fun `test ignores files outside the local file system`() {
        assertFalse(NginxFiles.isNginxConfig(LightVirtualFile("site.conf", "events {}\n")))
    }

    fun `test overrider moves generic nginx files to TextMate`() {
        val file = localFile("sites-available/example.com", "server {\n    listen 80;\n}\n")
        val byName = FileTypeManager.getInstance().getFileTypeByFileName(file.nameSequence)
        val overridden = NginxFileTypeOverrider().getOverriddenFileType(file)
        if (byName.name == TEXTMATE_FILE_TYPE) {
            assertNull(overridden)
        } else {
            assertEquals(TEXTMATE_FILE_TYPE, overridden?.name)
        }
    }

    fun `test highlights every detected file with the nginx grammar`() {
        for (file in listOf(
            localFile("nginx-edge.conf", "# empty\n"),
            localFile("sites-enabled/example.com", "server {\n    listen 80;\n}\n"),
            localFile("templates/default.conf.template", "server {\n    listen 80;\n}\n"),
        )) {
            assertEquals("nginx.conf", NginxSyntaxHighlighterFactory.grammarFile(file)?.name)
        }
        val other = localFile("notes.txt", "hello\n")
        assertSame(other, NginxSyntaxHighlighterFactory.grammarFile(other))
    }
}
