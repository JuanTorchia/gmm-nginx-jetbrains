package net.gmmhub.nginx

import com.intellij.testFramework.LightVirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.jetbrains.plugins.textmate.language.syntax.lexer.TextMateElementType

/** Highlights nginx files with the bundled grammar through the IDE's own TextMate lexer and Lua bundle. */
class NginxGrammarTest : BasePlatformTestCase() {
    private data class Token(val text: String, val scope: String)

    private fun tokenize(text: String): List<Token> {
        val lexer = NginxSyntaxHighlighterFactory().getSyntaxHighlighter(project, LightVirtualFile("nginx.conf")).highlightingLexer
        lexer.start(text)
        return buildList {
            while (lexer.tokenType != null) {
                val scope = (lexer.tokenType as? TextMateElementType)?.scope?.toString().orEmpty()
                add(Token(text.substring(lexer.tokenStart, lexer.tokenEnd), scope))
                lexer.advance()
            }
        }
    }

    private fun List<Token>.blockEnds(): List<Int> =
        runningFold(0) { offset, token -> offset + token.text.length }
            .zip(this)
            .filter { (_, token) -> token.scope.endsWith("punctuation.section.block.end.nginx") }
            .map { (offset, _) -> offset }

    fun `test a multi-line Lua table does not close the lua block`() {
        val text = """
            location /json {
                content_by_lua_block {
                    local body = {
                        status = "ok",
                        tags = { "a", "}" },
                    }
                    ngx.say(require("cjson").encode(body))
                }
                proxy_pass http://127.0.0.1:9000;
            }
        """.trimIndent() + "\n"
        val tokens = tokenize(text)
        assertEquals(listOf(text.indexOf("}\n    proxy_pass")), tokens.blockEnds())
        assertTrue(tokens.first { it.text.contains("ngx") }.scope.contains("source.lua"))
        assertEquals("source.nginx entity.name.function.directive.nginx", tokens.first { it.text == "proxy_pass" }.scope)
    }

    fun `test a one-line lua block closes at its own brace`() {
        val text = "content_by_lua_block { ngx.say({ a = 1 }) }\nlisten 80;\n"
        val tokens = tokenize(text)
        assertEquals(listOf(text.lastIndexOf('}')), tokens.blockEnds())
        assertEquals("source.nginx entity.name.function.directive.nginx", tokens.first { it.text == "listen" }.scope)
    }

    fun `test set_by_lua_block with variable highlights embedded Lua and closes cleanly`() {
        val text = """
            location / {
                set_by_lua_block ${'$'}res {
                    return ngx.var.arg_a
                }
                return 200 ${'$'}res;
            }
        """.trimIndent() + "\n"
        val tokens = tokenize(text)
        assertEquals(listOf(text.indexOf("}\n    return 200")), tokens.blockEnds())
        assertEquals("source.nginx keyword.control.block.nginx", tokens.first { it.text == "set_by_lua_block" }.scope)
        assertEquals("source.nginx variable.other.nginx", tokens.first { it.text == "\$res" }.scope)
        assertTrue(tokens.first { it.text.contains("ngx") }.scope.contains("source.lua"))
        assertEquals("source.nginx entity.name.function.directive.nginx", tokens.last { it.text == "return" }.scope)
    }

    fun `test Allman-style lua block with braced variable keeps Lua highlighting across nested tables`() {
        val text = """
            set_by_lua_block ${'$'}{res}
            {
                local t = {
                    a = 1,
                }
                return t.a
            }
            listen 80;
        """.trimIndent() + "\n"
        val tokens = tokenize(text)
        assertEquals(listOf(text.indexOf("}\nlisten 80;")), tokens.blockEnds())
        assertEquals("source.nginx keyword.control.block.nginx", tokens.first { it.text == "set_by_lua_block" }.scope)
        assertEquals("source.nginx variable.other.nginx", tokens.first { it.text == "\${res}" }.scope)
        assertTrue(tokens.first { it.text == "return" }.scope.contains("source.lua"))
        assertEquals("source.nginx entity.name.function.directive.nginx", tokens.first { it.text == "listen" }.scope)
    }

    fun `test escaped quotes and leveled long brackets stay inside embedded Lua`() {
        val text = """
            content_by_lua_block {
                local a = 'it\'s }'
                local b = "\"}\""
                local c = [==[
                    } {
                ]==]
                --[=[
                    }
                ]=]
                local t = { a = { 1, 2 }, fn = function() return { ok = true } end }
                ngx.say(#a, b, c, t.fn().ok)
            }
            proxy_pass http://app;
        """.trimIndent() + "\n"
        val tokens = tokenize(text)
        assertEquals(listOf(text.indexOf("}\nproxy_pass")), tokens.blockEnds())
        assertTrue(tokens.first { it.text.contains("ngx") }.scope.contains("source.lua"))
        assertEquals("source.nginx entity.name.function.directive.nginx", tokens.first { it.text == "proxy_pass" }.scope)
    }
}
