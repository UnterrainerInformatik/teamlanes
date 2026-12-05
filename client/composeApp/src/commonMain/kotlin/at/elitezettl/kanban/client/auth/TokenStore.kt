package at.elitezettl.kanban.client.auth

/**
 * Where the session survives a restart. The browser keeps [refreshToken] and [idToken] in `localStorage` and the
 * PKCE values of a running sign-in in `sessionStorage`; the access token is never stored.
 */
interface TokenStore {
    var refreshToken: String?
    var idToken: String?

    /** Verifier and state of the sign-in that is waiting for the redirect back. */
    var pendingSignIn: PendingSignIn?

    fun clear() {
        refreshToken = null
        idToken = null
        pendingSignIn = null
    }
}

/**
 * Verifier and state of a running sign-in, and the page's own [path] and [query] to restore after the redirect back,
 * which always lands on the start address.
 */
data class PendingSignIn(val verifier: String, val state: String, val query: String = "", val path: String = "/")

class MemoryTokenStore : TokenStore {
    override var refreshToken: String? = null
    override var idToken: String? = null
    override var pendingSignIn: PendingSignIn? = null
}
