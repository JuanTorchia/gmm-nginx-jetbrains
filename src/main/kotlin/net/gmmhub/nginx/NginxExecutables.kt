package net.gmmhub.nginx

import com.intellij.execution.configurations.PathEnvironmentVariableUtil
import java.io.File

/** Where an external executable (Node.js for the language server, nginx for `nginx -t`) comes from. */
internal sealed interface ExecutableLookup {
    data class Found(val executable: File) : ExecutableLookup
    data class ConfiguredPathInvalid(val path: String) : ExecutableLookup
    data object NotOnPath : ExecutableLookup
}

internal object NginxExecutables {
    /** [configuredPath] wins when set; otherwise [name] is looked up on PATH. */
    fun resolve(
        name: String,
        configuredPath: String,
        findOnPath: () -> File? = { findOnPath(name, PathEnvironmentVariableUtil.getPathVariableValue()) },
    ): ExecutableLookup {
        if (configuredPath.isNotBlank()) {
            val file = File(configuredPath.trim())
            return if (file.isFile && file.canExecute()) {
                ExecutableLookup.Found(file)
            } else {
                ExecutableLookup.ConfiguredPathInvalid(configuredPath.trim())
            }
        }
        return findOnPath()?.let { ExecutableLookup.Found(it) } ?: ExecutableLookup.NotOnPath
    }

    // PathEnvironmentVariableUtil's finders are deprecated from 263 and their replacement (findFirst) does not exist in 261.
    fun findOnPath(
        name: String,
        pathValue: String?,
        // Empty outside Windows, where the bare name is the executable.
        extensions: List<String> = PathEnvironmentVariableUtil.getWindowsExecutableFileExtensions().ifEmpty { listOf("") },
        isExecutable: (File) -> Boolean = { it.isFile && it.canExecute() },
    ): File? =
        PathEnvironmentVariableUtil.getPathDirs(pathValue.orEmpty()).asSequence()
            .flatMap { dir -> extensions.asSequence().map { File(dir, name + it) } }
            .firstOrNull(isExecutable)
}
