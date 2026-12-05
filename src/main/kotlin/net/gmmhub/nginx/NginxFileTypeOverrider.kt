package net.gmmhub.nginx

import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.fileTypes.impl.FileTypeOverrider
import com.intellij.openapi.vfs.VirtualFile

/**
 * Moves nginx files that a generic file type claims (plain text for `sites-available/example.com`, INI or
 * unknown for `*.conf.template`) to the TextMate file type, so they get the nginx grammar and the language server.
 */
class NginxFileTypeOverrider : FileTypeOverrider {
    override fun getOverriddenFileType(file: VirtualFile): FileType? {
        if (file.isDirectory || !NginxFiles.isCandidate(file)) return null
        if (NginxFiles.nameBasedFileTypeName(file) == TEXTMATE_FILE_TYPE) return null
        if (!NginxFiles.isNginxConfig(file)) return null
        return FileTypeManager.getInstance().findFileTypeByName(TEXTMATE_FILE_TYPE)
    }
}
