package net.gmmhub.nginx

import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import java.io.IOException

/** Decides which files get nginx support: by name first, then by location and content in generic files. */
internal object NginxFiles {
    /**
     * File types that only mean "some text with this name". Content detection never touches a file
     * another plugin claimed with a specific type.
     */
    private val GENERIC_FILE_TYPES = setOf("PLAIN_TEXT", "UNKNOWN", "Ini", "Properties", TEXTMATE_FILE_TYPE)

    private const val PREFIX_BYTES = 64 * 1024
    private const val YAML_PREFIX_BYTES = 512 * 1024

    private val DETECTION = Key.create<Pair<Long, Boolean>>("nginx.content.detection")
    private val INGRESS_DETECTION = Key.create<Pair<Long, Boolean>>("nginx.ingress.yaml.detection")

    fun isNginxConfig(file: VirtualFile): Boolean =
        !file.isDirectory && (NginxDetection.matchesByName(file.name) || isDetectedByContent(file))

    /** Files routed to the bundled language server; YAML keeps its native IDE file type and highlighting. */
    fun isLanguageServerFile(file: VirtualFile): Boolean = isNginxConfig(file) || isIngressNginxYaml(file)

    fun isIngressNginxYaml(file: VirtualFile): Boolean {
        if (file.isDirectory || !file.isInLocalFileSystem || file.extension?.lowercase() !in setOf("yaml", "yml")) return false
        val stamp = file.modificationStamp
        file.getUserData(INGRESS_DETECTION)?.let { (cachedStamp, detected) -> if (cachedStamp == stamp) return detected }
        val detected = NginxIngressYaml.looksRelevant(file.name, readPrefix(file, YAML_PREFIX_BYTES))
        file.putUserData(INGRESS_DETECTION, stamp to detected)
        return detected
    }

    /** Files that may become nginx files once their content is read. */
    fun isCandidate(file: VirtualFile): Boolean =
        NginxDetection.isLocationCandidate(file.name, ancestorNames(file)) || NginxDetection.isContentCandidate(file.name)

    fun nameBasedFileTypeName(file: VirtualFile): String =
        FileTypeManager.getInstance().getFileTypeByFileName(file.nameSequence).name

    private fun isDetectedByContent(file: VirtualFile): Boolean {
        if (!file.isInLocalFileSystem) return false
        val inNginxLocation = NginxDetection.isLocationCandidate(file.name, ancestorNames(file))
        if (!inNginxLocation && !NginxDetection.isContentCandidate(file.name)) return false
        if (nameBasedFileTypeName(file) !in GENERIC_FILE_TYPES) return false

        val stamp = file.modificationStamp
        file.getUserData(DETECTION)?.let { (cachedStamp, detected) -> if (cachedStamp == stamp) return detected }
        val text = readPrefix(file, PREFIX_BYTES)
        val detected = if (inNginxLocation) NginxDetection.looksLikeNginx(text) else NginxDetection.looksLikeNginxConfig(text)
        file.putUserData(DETECTION, stamp to detected)
        return detected
    }

    private fun ancestorNames(file: VirtualFile): List<String> =
        generateSequence(file.parent) { it.parent }.map { it.name }.toList()

    // nginx configs are ASCII; asking the file for its charset would recurse into the file type lookup.
    private fun readPrefix(file: VirtualFile, limit: Int): String =
        try {
            file.inputStream.use { String(it.readNBytes(limit), Charsets.UTF_8) }
        } catch (_: IOException) {
            ""
        }
}

/** Minimal activation filter; the language server performs the authoritative annotation-scoped YAML scan. */
internal object NginxIngressYaml {
    private const val ANNOTATION_PREFIX = "nginx.ingress.kubernetes.io/"
    private val KIND = Regex("""^\s*kind\s*:\s*["']?Ingress["']?\s*(?:#.*)?$""")
    private val API_VERSION = Regex("""^\s*apiVersion\s*:\s*["']?(?:networking\.k8s\.io|extensions)/""")
    private val CLASS = Regex(
        """^\s*(?:ingressClassName|["']?kubernetes\.io/ingress\.class["']?)\s*:\s*["']?nginx\b""",
        RegexOption.IGNORE_CASE,
    )
    private val VALUES_INGRESS = Regex("""^\s*ingress\s*:""")
    private val GATEWAY_API = Regex(
        """^[ \t]*apiVersion[ \t]*:[ \t]+(?:"gateway\.networking\.k8s\.io/(?:v1|v1beta1)"|'gateway\.networking\.k8s\.io/(?:v1|v1beta1)'|gateway\.networking\.k8s\.io/(?:v1|v1beta1))(?:[ \t]+#.*)?[ \t]*$""",
    )
    private val GATEWAY_KIND = Regex(
        """^[ \t]*kind[ \t]*:[ \t]+(?:"(?:GatewayClass|Gateway|HTTPRoute|GRPCRoute|TLSRoute|ReferenceGrant|BackendTLSPolicy)"|'(?:GatewayClass|Gateway|HTTPRoute|GRPCRoute|TLSRoute|ReferenceGrant|BackendTLSPolicy)'|(?:GatewayClass|Gateway|HTTPRoute|GRPCRoute|TLSRoute|ReferenceGrant|BackendTLSPolicy))(?:[ \t]+#.*)?[ \t]*$""",
    )
    private val YAML_DOCUMENT_BOUNDARY = Regex("""^(?:---|\.\.\.)(?:[ \t]+#.*)?[ \t]*$""")
    private val YAML_KEY = Regex("""^\s*[A-Za-z][A-Za-z0-9./-]*\s*:""")

    fun looksRelevant(fileName: String, text: CharSequence): Boolean {
        val documents = text.lineSequence().fold(mutableListOf(mutableListOf<String>())) { result, line ->
            if (YAML_DOCUMENT_BOUNDARY.matches(line)) result.add(mutableListOf())
            else result.last().add(line)
            result
        }
        return documents.any { lines ->
            val rootIndent = lines.filter(YAML_KEY::containsMatchIn).minOfOrNull(::indentation) ?: -1
            val rootLines = lines.filter { indentation(it) == rootIndent }
            val manifest = rootLines.any(API_VERSION::containsMatchIn) && rootLines.any(KIND::matches)
            val gatewayApi = rootLines.any(GATEWAY_API::matches) && rootLines.any(GATEWAY_KIND::matches)
            val values = fileName.lowercase().let { it.endsWith("values.yaml") || it.endsWith("values.yml") } &&
                lines.any(VALUES_INGRESS::containsMatchIn)
            gatewayApi || ((manifest || values) && (lines.any { it.contains(ANNOTATION_PREFIX) } || lines.any(CLASS::containsMatchIn)))
        }
    }

    private fun indentation(line: String): Int = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
}

internal const val TEXTMATE_FILE_TYPE = "textmate"
