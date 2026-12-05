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

    private val DETECTION = Key.create<Pair<Long, Boolean>>("nginx.content.detection")

    fun isNginxConfig(file: VirtualFile): Boolean =
        !file.isDirectory && (NginxDetection.matchesByName(file.name) || isDetectedByContent(file))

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
        val text = readPrefix(file)
        val detected = if (inNginxLocation) NginxDetection.looksLikeNginx(text) else NginxDetection.looksLikeNginxConfig(text)
        file.putUserData(DETECTION, stamp to detected)
        return detected
    }

    private fun ancestorNames(file: VirtualFile): List<String> =
        generateSequence(file.parent) { it.parent }.map { it.name }.toList()

    // nginx configs are ASCII; asking the file for its charset would recurse into the file type lookup.
    private fun readPrefix(file: VirtualFile): String =
        try {
            file.inputStream.use { String(it.readNBytes(PREFIX_BYTES), Charsets.UTF_8) }
        } catch (_: IOException) {
            ""
        }
}

internal const val TEXTMATE_FILE_TYPE = "textmate"
