package at.elitezettl.kanban.client.auth

import at.elitezettl.kanban.client.api.kanbanJson
import kotlinx.serialization.Serializable

/**
 * `GET /api/access`, read before anything else: [mode] `keycloak` with [oidcUrl] and [clientId] to sign in with, or
 * `open` without any sign-in; [defaultLanguage] is the installation's default language and [defaultBoard] its
 * default board (both `null` from an older backend).
 */
@Serializable
data class AccessConfig(
    val mode: String,
    val oidcUrl: String? = null,
    val clientId: String? = null,
    val defaultLanguage: String? = null,
    val defaultBoard: String? = null,
) {

    val open: Boolean get() = mode == OPEN

    /** The installation's default board, [FALLBACK_BOARD] when an older backend does not name it. */
    val board: String get() = defaultBoard ?: FALLBACK_BOARD

    companion object {
        const val OPEN = "open"
        const val KEYCLOAK = "keycloak"

        /** The default board of a backend that does not send [defaultBoard]. */
        const val FALLBACK_BOARD = "cms"

        /**
         * Reads the answer of `GET /api/access`.
         *
         * @throws IllegalArgumentException when it is not a known mode, or Keycloak mode without OIDC settings
         */
        fun parse(json: String): AccessConfig {
            val config = kanbanJson.decodeFromString(serializer(), json)
            require(config.mode == OPEN || config.mode == KEYCLOAK) { "unknown access mode ${config.mode}" }
            require(config.open || (config.oidcUrl != null && config.clientId != null)) { "OIDC settings missing" }
            return config
        }
    }
}
