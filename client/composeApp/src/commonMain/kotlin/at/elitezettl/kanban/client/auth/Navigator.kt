package at.elitezettl.kanban.client.auth

import io.ktor.http.formUrlEncode

/** The page the client runs in: its address, the redirect back from the login and leaving for another URL. */
interface Navigator {

    /** The start address of the app (`/`); registered as redirect URI of the client. */
    val redirectUri: String

    /** The path of the current address, starting with `/`. */
    fun path(): String

    /** The query parameters of the current address. */
    fun query(): Map<String, String>

    /** Sets the address to [path] with [query] (form-encoded, empty for none) without a reload or history entry. */
    fun replaceAddress(path: String, query: String)

    /** Moves to [path] of this app without a reload, as a new history entry. */
    fun pushAddress(path: String)

    /** Calls [listener] when the browser goes back or forward within the app. */
    fun onAddressChange(listener: () -> Unit)

    /** Leaves the page for [url]. */
    fun go(url: String)

    /** Opens [url] in a new tab without access back to this page (`noopener`); this page stays as it is. */
    fun open(url: String)
}

/** Parameters the login adds to the redirect back; everything else in the query belongs to the page. */
val OIDC_PARAMETERS = setOf("code", "state", "session_state", "iss", "error", "error_description", "error_uri")

/**
 * [query] without the [OIDC_PARAMETERS], form-encoded; kept across a sign-in (with the path) so flags such as
 * `kiosk=1` survive.
 */
fun pageQuery(query: Map<String, String>): String =
    query.filterKeys { it !in OIDC_PARAMETERS }.toList().formUrlEncode()
