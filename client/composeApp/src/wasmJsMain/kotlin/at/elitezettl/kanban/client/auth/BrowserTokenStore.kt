@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client.auth

import kotlinx.browser.localStorage
import kotlinx.browser.sessionStorage
import org.w3c.dom.Storage
import kotlin.js.ExperimentalWasmJsInterop

/**
 * The offline refresh token and the ID token in `localStorage`, so the wall screen survives browser restarts; the
 * PKCE verifier, state, page path and query of a running sign-in in `sessionStorage`, deleted after the redirect back.
 */
class BrowserTokenStore : TokenStore {
    override var refreshToken: String?
        get() = localStorage.getItem(REFRESH)
        set(value) = localStorage.put(REFRESH, value)

    override var idToken: String?
        get() = localStorage.getItem(ID)
        set(value) = localStorage.put(ID, value)

    override var pendingSignIn: PendingSignIn?
        get() {
            val verifier = sessionStorage.getItem(VERIFIER) ?: return null
            val state = sessionStorage.getItem(STATE) ?: return null
            return PendingSignIn(
                verifier,
                state,
                sessionStorage.getItem(QUERY).orEmpty(),
                sessionStorage.getItem(PATH) ?: "/",
            )
        }
        set(value) {
            sessionStorage.put(VERIFIER, value?.verifier)
            sessionStorage.put(STATE, value?.state)
            sessionStorage.put(QUERY, value?.query?.takeIf { it.isNotEmpty() })
            sessionStorage.put(PATH, value?.path)
        }

    private fun Storage.put(key: String, value: String?) {
        if (value == null) removeItem(key) else setItem(key, value)
    }

    private companion object {
        const val REFRESH = "kanban.refreshToken"
        const val ID = "kanban.idToken"
        const val VERIFIER = "kanban.pkce.verifier"
        const val STATE = "kanban.pkce.state"
        const val QUERY = "kanban.pkce.query"
        const val PATH = "kanban.pkce.path"
    }
}
