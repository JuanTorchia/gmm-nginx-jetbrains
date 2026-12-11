package net.gmmhub.nginx

/** File name, location and content rules, aligned with the VS Code extension's `nginx` language. */
internal object NginxDetection {
    /** Lines inspected when the content decides whether a file is nginx. */
    const val LINE_LIMIT = 200

    /** Ancestor directories inspected for an `nginx` folder. */
    private const val ANCESTOR_LIMIT = 6

    private val EXACT_NAMES = setOf(
        "nginx.conf", "fastcgi_params", "fastcgi.conf", "scgi_params", "uwsgi_params", "proxy_params",
    )
    private val NAME_PATTERN = Regex("""nginx.*\.conf(?:\.j2)?|.+\.nginx(?:\.conf)?\.j2|.+\.nginx\.conf|.+\.(nginx|nginxconf)""", RegexOption.IGNORE_CASE)
    private val SITES_DIRS = setOf("sites-available", "sites-enabled")

    // Apache (`<VirtualHost>`, `<Directory>`) also lives in sites-available/ and conf.d/.
    private val XML_TAG = Regex("""^\s*</?[A-Za-z]""")

    // A block nginx opens with `{`, or a common directive that ends with `;`.
    private val NGINX_STATEMENT = Regex(
        """^\s*(?:(?:http|events|stream|mail|server|location|upstream|map|geo|split_clients|types|if|limit_except)\b[^;{}#=]*\{""" +
            """|(?:listen|server_name|root|alias|index|proxy_pass|fastcgi_pass|uwsgi_pass|scgi_pass|grpc_pass|return|rewrite|""" +
            """try_files|include|ssl_certificate|ssl_certificate_key|add_header|proxy_set_header|fastcgi_param|uwsgi_param|""" +
            """access_log|error_log|worker_processes|worker_connections|sendfile|keepalive_timeout|client_max_body_size)\s[^;#=]*;)""",
    )

    // What a main nginx.conf starts with (the VS Code `firstLine` rule), for `.conf` files anywhere.
    private val MAIN_CONFIG_MARKER = Regex("""^\s*(?:user\s+\S+.*;|worker_processes\s|events\s*\{|http\s*\{|#\s*nginx\b)""")
    private val SERVER_BLOCK = Regex("""^\s*server\s*\{""")
    private val SERVER_DIRECTIVE = Regex("""^\s*(?:listen|server_name)\s[^;#=]*;""")

    /** Names that are nginx whatever they contain: `nginx.conf`, `nginx*.conf`, `*.nginx`, `fastcgi_params`, … */
    fun matchesByName(name: String): Boolean = name in EXACT_NAMES || NAME_PATTERN.matches(name)

    /**
     * Places nginx configs usually live, which other software shares: files in `sites-available` and `sites-enabled`,
     * `.conf` files in `conf.d`, `*.conf.template` (official Docker image), `*.conf.j2` (Ansible) and `.conf`/`.template` files under an `nginx/`
     * folder. [ancestors] are directory names, nearest first. The content still has to look like nginx.
     */
    fun isLocationCandidate(name: String, ancestors: List<String>): Boolean {
        val parent = ancestors.firstOrNull()
        return name.endsWith(".conf.template") || name.endsWith(".conf.j2") ||
            parent in SITES_DIRS ||
            (parent == "conf.d" && name.endsWith(".conf")) ||
            ("nginx" in ancestors.take(ANCESTOR_LIMIT) && (name.endsWith(".conf") || name.endsWith(".template")))
    }

    /** Any other `.conf` file is nginx only when it reads like a main config or a server block. */
    fun isContentCandidate(name: String): Boolean = name.endsWith(".conf", ignoreCase = true)

    /** Lenient check for files in nginx locations: one nginx statement and no Apache-style tags. */
    fun looksLikeNginx(text: CharSequence): Boolean {
        var statement = false
        for (line in text.lineSequence().take(LINE_LIMIT)) {
            if (XML_TAG.containsMatchIn(line)) return false
            if (!statement && NGINX_STATEMENT.containsMatchIn(line)) statement = true
        }
        return statement
    }

    /** Strict check for `.conf` files anywhere: main config markers, or a `server {` block with `listen`/`server_name`. */
    fun looksLikeNginxConfig(text: CharSequence): Boolean {
        var serverBlock = false
        var serverDirective = false
        for (line in text.lineSequence().take(LINE_LIMIT)) {
            if (XML_TAG.containsMatchIn(line)) return false
            if (MAIN_CONFIG_MARKER.containsMatchIn(line)) return true
            serverBlock = serverBlock || SERVER_BLOCK.containsMatchIn(line)
            serverDirective = serverDirective || SERVER_DIRECTIVE.containsMatchIn(line)
        }
        return serverBlock && serverDirective
    }

    private val TOP_LEVEL_MAIN_BLOCK = Regex("""^(?:events|http|stream)\s*\{""", RegexOption.MULTILINE)

    /** A config `nginx -t -c` can load on its own: it has a top-level `events`, `http` or `stream` block. */
    fun isMainConfig(text: CharSequence): Boolean = TOP_LEVEL_MAIN_BLOCK.containsMatchIn(text)
}
