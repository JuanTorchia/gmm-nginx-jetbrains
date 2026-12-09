package net.gmmhub.nginx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
        val extension = if (File.pathSeparatorChar == ';') ".exe" else ""
        val node = File(bin, "node$extension").apply { createNewFile(); setExecutable(true) }
        assertEquals(node, NginxExecutables.findOnPath("node", bin.path, listOf(extension)) { it == node })
        assertNotNull(NginxExecutables.findOnPath("node", System.getenv("PATH")))
    }

    @Test
    fun `runs a Docker image with the config folder mounted read-only`() {
        val config = File(temp.root, "nginx.conf").toPath()
        val docker = File(temp.root, if (File.pathSeparatorChar == ';') "docker.exe" else "docker")
        val command = NginxConfigTest.dockerImageCommand(docker, "nginx:1.27", config)
        assertEquals(
            listOf(docker.path, "run", "--rm", "--network", "none", "-v", "${temp.root}:/etc/nginx:ro", "nginx:1.27", "nginx", "-t", "-c", "/etc/nginx/nginx.conf"),
            command.commandLine.getCommandLineList(null),
        )
        assertEquals(File(temp.root, "conf.d/app.conf").path, command.localPath("/etc/nginx/conf.d/app.conf"))
    }

    @Test
    fun `maps container paths only when the project mirrors them`() {
        val docker = File(temp.root, if (File.pathSeparatorChar == ';') "docker.exe" else "docker")
        val command = NginxConfigTest.dockerContainerCommand(docker, "web", null)
        assertEquals(listOf(docker.path, "exec", "web", "nginx", "-t"), command.commandLine.getCommandLineList(null))
        assertNull(command.localPath("/etc/nginx/nginx.conf"))
    }

    @Test
    fun `reads log paths from a config`() {
        val text = """
            error_log /var/log/nginx/error.log warn;
            error_log stderr;
            access_log "logs/access.log" main;
            access_log off;
            access_log syslog:server=10.0.0.1;
            access_log /var/log/nginx/${'$'}host.log;
        """.trimIndent()
        assertEquals(listOf("/var/log/nginx/error.log", "logs/access.log"), NginxLogs.logPaths(text))
    }
}
