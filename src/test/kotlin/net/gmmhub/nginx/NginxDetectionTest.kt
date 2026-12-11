package net.gmmhub.nginx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NginxDetectionTest {
    @Test
    fun `matches nginx file names`() {
        listOf("nginx.conf", "nginx-proxy.conf", "fastcgi_params", "proxy_params", "site.nginx", "app.nginx.conf", "x.nginxconf", "nginx.conf.j2", "site.nginx.j2")
            .forEach { assertTrue(it, NginxDetection.matchesByName(it)) }
        listOf("default.conf", "httpd.conf", "nginx.txt", "redis.conf.j2").forEach { assertFalse(it, NginxDetection.matchesByName(it)) }
    }

    @Test
    fun `treats nginx locations as candidates`() {
        assertTrue(NginxDetection.isLocationCandidate("example.com", listOf("sites-available", "nginx", "etc")))
        assertTrue(NginxDetection.isLocationCandidate("example.com", listOf("sites-enabled")))
        assertTrue(NginxDetection.isLocationCandidate("app.conf", listOf("conf.d")))
        assertTrue(NginxDetection.isLocationCandidate("default.conf.template", listOf("templates")))
        assertTrue(NginxDetection.isLocationCandidate("app.template", listOf("templates", "nginx")))
        assertTrue(NginxDetection.isLocationCandidate("vhost.conf.j2", listOf("templates", "nginx", "roles")))
        assertTrue(NginxDetection.isLocationCandidate("site.conf.j2", listOf("templates")))
        assertFalse(NginxDetection.isLocationCandidate("app.ini", listOf("conf.d")))
        assertFalse(NginxDetection.isLocationCandidate("app.template", listOf("templates")))
    }

    @Test
    fun `recognizes nginx content in nginx locations`() {
        assertTrue(NginxDetection.looksLikeNginx("server {\n    listen 80;\n}\n"))
        assertTrue(NginxDetection.looksLikeNginx("location /api/ {\n    proxy_pass http://app;\n}\n"))
        assertTrue(NginxDetection.looksLikeNginx("proxy_set_header Host \$host;\n"))
    }

    @Test
    fun `leaves Apache and other configs alone`() {
        assertFalse(NginxDetection.looksLikeNginx("<VirtualHost *:80>\n    ServerName example.com\n</VirtualHost>\n"))
        assertFalse(NginxDetection.looksLikeNginx("listen = 127.0.0.1:9000\npm = dynamic\n"))
        assertFalse(NginxDetection.looksLikeNginx("[www]\nuser = www-data\n"))
    }

    @Test
    fun `requires a main config or a server block for conf files anywhere`() {
        assertTrue(NginxDetection.looksLikeNginxConfig("user www-data;\nworker_processes auto;\n"))
        assertTrue(NginxDetection.looksLikeNginxConfig("events {\n}\n"))
        assertTrue(NginxDetection.looksLikeNginxConfig("server {\n    listen 80;\n    server_name a.test;\n}\n"))
        assertFalse(NginxDetection.looksLikeNginxConfig("location / {\n    root /srv;\n}\n"))
        assertFalse(NginxDetection.looksLikeNginxConfig("[Unit]\nDescription=app\n"))
    }

    @Test
    fun `finds configs nginx -t can load on its own`() {
        assertTrue(NginxDetection.isMainConfig("worker_processes 1;\nevents {}\nhttp {\n}\n"))
        assertFalse(NginxDetection.isMainConfig("server {\n    listen 80;\n}\n"))
        assertFalse(NginxDetection.isMainConfig("server {\n  http {\n}\n"))
    }
}
