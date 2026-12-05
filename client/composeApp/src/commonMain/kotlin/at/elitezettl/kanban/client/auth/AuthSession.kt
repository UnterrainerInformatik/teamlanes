package at.elitezettl.kanban.client.auth

import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.TokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

sealed interface AuthState {
    data object Starting : AuthState

    /** The token endpoint cannot be reached; the stored session is kept and tried again. */
    data object Waiting : AuthState
    data object SignedIn : AuthState

    /** The page is leaving for the login or the end-session page. */
    data object Redirecting : AuthState
    data class Failed(val reason: SignInFailure) : AuthState
}

/** Why a sign-in failed; the client words it in the interface language. */
sealed interface SignInFailure {
    /** The login answered with an error; [description] is its own text (`error_description`, else `error`). */
    data class Provider(val description: String) : SignInFailure

    /** The token endpoint refused the code with [error]. */
    data class Rejected(val error: String) : SignInFailure

    /** The token endpoint could not be reached. */
    data object Unreachable : SignInFailure
}

/**
 * The signed-in session of the client: the access token in memory, the offline refresh token in [store]. Refreshes
 * are shared ([Mutex]) and scheduled [refreshMargin] before the access token expires. A refused grant clears the store
 * and starts a new sign-in; an unreachable token endpoint keeps the store and is retried with back-off.
 */
class AuthSession(
    private val oidc: OidcClient,
    private val store: TokenStore,
    private val navigator: Navigator,
    private val scope: CoroutineScope,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val retryDelays: List<Duration> = listOf(1.seconds, 2.seconds, 5.seconds, 10.seconds, 30.seconds),
    private val refreshMargin: Duration = 30.seconds,
) : ClientSession {

    private val _state = MutableStateFlow<AuthState>(AuthState.Starting)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var access: AccessToken? = null
    private var scheduled: Job? = null
    private var leaving = false

    /** Handles the redirect back from the login, or resumes the stored session, or starts a sign-in. */
    override suspend fun start(): AuthState {
        val query = navigator.query()
        if ("code" in query || "error" in query) {
            val pending = store.pendingSignIn
            store.pendingSignIn = null
            navigator.replaceAddress(pending?.path ?: navigator.path(), pending?.query ?: pageQuery(query))
            query["error"]?.let { return fail(SignInFailure.Provider(query["error_description"] ?: it)) }
            if (pending == null || !Pkce.stateMatches(pending.state, query["state"])) {
                signIn()
                return _state.value
            }
            return try {
                accept(oidc.exchangeCode(query.getValue("code"), navigator.redirectUri, pending.verifier))
                signedIn()
            } catch (e: GrantRejected) {
                fail(SignInFailure.Rejected(e.error))
            } catch (_: TokenEndpointUnavailable) {
                fail(SignInFailure.Unreachable)
            }
        }
        if (store.refreshToken == null) {
            signIn()
            return _state.value
        }
        var attempt = 0
        while (true) {
            try {
                mutex.withLock { refreshLocked() }
                return signedIn()
            } catch (_: GrantRejected) {
                return _state.value
            } catch (_: TokenEndpointUnavailable) {
                _state.value = AuthState.Waiting
                delay(retryDelays[attempt.coerceAtMost(retryDelays.lastIndex)])
                attempt++
            }
        }
    }

    override suspend fun accessToken(): String? {
        val current = access
        if (current != null && !nearExpiry(current)) return current.value
        return renew(current?.value)
    }

    override suspend fun refreshAfterRejection(rejected: String?): String? = renew(rejected)

    override fun requireSignIn() {
        store.clear()
        access = null
        scheduled?.cancel()
        scope.launch { signIn() }
    }

    /** Clears the stored session and ends the Keycloak session; the end-session page sends the browser back here. */
    override suspend fun signOut() {
        val idToken = store.idToken
        store.clear()
        access = null
        scheduled?.cancel()
        leave(oidc.endSessionUrl(navigator.redirectUri, idToken) ?: navigator.redirectUri)
    }

    /**
     * A new access token unless another caller replaced [seen] meanwhile. `null` when the session is gone (a sign-in
     * has been started); [ApiException.Unreachable] when the token endpoint cannot be reached.
     */
    private suspend fun renew(seen: String?): String? = mutex.withLock {
        val current = access
        if (current != null && current.value != seen && !nearExpiry(current)) return current.value
        try {
            refreshLocked()
        } catch (_: GrantRejected) {
            null
        } catch (e: TokenEndpointUnavailable) {
            throw ApiException.Unreachable(e)
        }
    }

    /** Must hold [mutex]. Returns the new access token; on a refused grant the store is cleared and a sign-in starts. */
    private suspend fun refreshLocked(): String {
        val refreshToken = store.refreshToken ?: run {
            signIn()
            throw GrantRejected("no_refresh_token")
        }
        val response = try {
            oidc.refresh(refreshToken)
        } catch (e: GrantRejected) {
            store.clear()
            access = null
            signIn()
            throw e
        }
        return accept(response)
    }

    private fun accept(response: TokenResponse): String {
        response.refreshToken?.let { store.refreshToken = it }
        response.idToken?.let { store.idToken = it }
        val token = AccessToken(response.accessToken, now() + response.expiresIn * 1000)
        access = token
        schedule(token)
        return token.value
    }

    private fun schedule(token: AccessToken) {
        scheduled?.cancel()
        scheduled = scope.launch {
            delay((token.expiresAt - now()).milliseconds - refreshMargin)
            var attempt = 0
            while (true) {
                try {
                    renew(token.value)
                    return@launch
                } catch (_: ApiException.Unreachable) {
                    delay(retryDelays[attempt.coerceAtMost(retryDelays.lastIndex)])
                    attempt++
                }
            }
        }
    }

    private fun nearExpiry(token: AccessToken): Boolean = now() >= token.expiresAt - refreshMargin.inWholeMilliseconds

    private fun signedIn(): AuthState {
        _state.value = AuthState.SignedIn
        return AuthState.SignedIn
    }

    private fun fail(reason: SignInFailure): AuthState {
        _state.value = AuthState.Failed(reason)
        return _state.value
    }

    private suspend fun signIn() {
        val pending = PendingSignIn(Pkce.newVerifier(), Pkce.newState(), pageQuery(navigator.query()), navigator.path())
        store.pendingSignIn = pending
        leave(oidc.authorizationUrl(navigator.redirectUri, pending))
    }

    private fun leave(url: String) {
        if (leaving) return
        leaving = true
        _state.value = AuthState.Redirecting
        navigator.go(url)
    }
}
