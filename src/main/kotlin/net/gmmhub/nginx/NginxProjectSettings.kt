package net.gmmhub.nginx

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project

/**
 * Settings a team shares through `.idea/gmm-nginx.xml`: the directives of the modules its nginx is built with,
 * and the Mozilla TLS profile its servers follow.
 */
@Service(Service.Level.PROJECT)
@State(name = "NginxProjectSettings", storages = [Storage("gmm-nginx.xml")])
class NginxProjectSettings : SimplePersistentStateComponent<NginxProjectSettings.ProjectState>(ProjectState()) {

    class ProjectState : BaseState() {
        var ignoredDirectives by string()
        var tlsProfile by string()
    }

    var ignoredDirectives: String
        get() = state.ignoredDirectives.orEmpty()
        set(value) {
            state.ignoredDirectives = NginxSettings.normalizeList(value)
        }

    /** TLS profile for this project; null means the application-wide profile. */
    var tlsProfile: String?
        get() = state.tlsProfile?.takeIf { it in NginxSettings.TLS_PROFILES }
        set(value) {
            state.tlsProfile = value?.takeIf { it in NginxSettings.TLS_PROFILES }
        }

    fun ignoreDirective(name: String) {
        ignoredDirectives = "$ignoredDirectives $name"
    }

    fun asLspConfiguration(certViewInstalled: Boolean): Map<String, Any> =
        NginxSettings.getInstance().asLspConfiguration(NginxSettings.splitList(ignoredDirectives), tlsProfile, certViewInstalled)

    companion object {
        fun getInstance(project: Project): NginxProjectSettings = project.service()
    }
}
