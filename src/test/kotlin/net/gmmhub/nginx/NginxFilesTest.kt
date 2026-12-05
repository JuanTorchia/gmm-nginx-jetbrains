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
    }

    fun `test recognizes generic conf files by content`() {
        assertTrue(NginxFiles.isNginxConfig(localFile("deploy/site.conf", "server {\n    listen 443 ssl;\n    server_name a.test;\n}\n")))
    }

    fun `test leaves other files alone`() {
        assertFalse(NginxFiles.isNginxConfig(localFile("sites-available/000-default.conf", "<VirtualHost *:80>\n</VirtualHost>\n")))
        assertFalse(NginxFiles.isNginxConfig(localFile("conf.d/www.conf", "[www]\nlisten = 127.0.0.1:9000\n")))
        assertFalse(NginxFiles.isNginxConfig(localFile("notes.txt", "server {\n    listen 80;\n}\n")))
    }

    fun `test redetects after the file changes`() {
        val file = localFile("deploy/edge.conf", "[metadata]\n")
        assertFalse(NginxFiles.isNginxConfig(file))
        File(file.path).writeText("http {\n}\n")
        file.refresh(false, false)
        assertTrue(NginxFiles.isNginxConfig(file))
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
