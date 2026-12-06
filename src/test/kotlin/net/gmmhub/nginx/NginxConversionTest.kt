package net.gmmhub.nginx

import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NginxConversionTest {
    @Test
    fun `parses a language-server conversion response`() {
        val response = JsonObject().apply {
            addProperty("content", "example.test {\n}\n")
            addProperty("title", "Converted Caddyfile")
        }
        assertEquals(
            NginxConversionResult("example.test {\n}\n", "Converted Caddyfile"),
            NginxConversion.parse(response),
        )
    }

    @Test
    fun `rejects a response without content`() {
        assertNull(NginxConversion.parse(JsonObject()))
        assertNull(NginxConversion.parse(mapOf("content" to "x")))
    }
}
