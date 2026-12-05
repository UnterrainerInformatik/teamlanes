package at.elitezettl.kanban.client.api

/**
 * What the API layer needs from the sign-in: the current access token, a refresh after a `401` that concurrent
 * callers share, and a way to start a new sign-in when the token is refused again.
 */
interface TokenSource {

    /** The current access token, or `null` when there is none (a sign-in is then running). */
    suspend fun accessToken(): String?

    /**
     * Refreshes after [rejected] was answered with `401`. Callers that arrive while a refresh runs, or with a token
     * that has already been replaced, get the new token without a second refresh. `null` when no new token can be
     * obtained.
     */
    suspend fun refreshAfterRejection(rejected: String?): String?

    /** Drops the session and sends the user to the login. */
    fun requireSignIn()

    /** The `username` sent as `X-Kanban-Person` (open mode, a person chosen in this browser), else `null`. */
    fun person(): String? = null
}

/** Header with which a request in open mode names the person it acts for. */
const val PERSON_HEADER = "X-Kanban-Person"
