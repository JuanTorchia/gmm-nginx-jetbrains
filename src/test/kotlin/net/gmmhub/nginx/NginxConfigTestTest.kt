package net.gmmhub.nginx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NginxConfigTestTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `finds the line nginx blames`() {
        val output = """
            nginx: [emerg] unknown directive "proxy_pas" in /etc/nginx/conf.d/app.conf:12
            nginx: configuration file /etc/nginx/nginx.conf test failed
        """.trimIndent()
        assertEquals(NginxConfigTest.Location("/etc/nginx/conf.d/app.conf", 12), NginxConfigTest.errorLocation(output))
        assertNull(NginxConfigTest.errorLocation("nginx: configuration file /etc/nginx/nginx.conf test is successful"))
    }

    @Test
    fun `resolves executables from settings or PATH`() {
        val onPath = File("/usr/sbin/nginx")
        assertEquals(ExecutableLookup.Found(onPath), NginxExecutables.resolve("nginx", "") { onPath })
        assertEquals(ExecutableLookup.NotOnPath, NginxExecutables.resolve("nginx", " ") { null })
        val missing = File(temp.root, "missing").path
        assertEquals(ExecutableLookup.ConfiguredPathInvalid(missing), NginxExecutables.resolve("nginx", missing) { onPath })
        val bin = temp.newFolder("bin")
        val node = File(bin, "node").apply { createNewFile(); setExecutable(true) }
        assertEquals(node, NginxExecutables.findOnPath("node", bin.path, listOf("")))
    }
}
