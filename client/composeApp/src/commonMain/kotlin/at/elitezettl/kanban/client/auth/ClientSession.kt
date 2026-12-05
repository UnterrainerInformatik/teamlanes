package at.elitezettl.kanban.client.auth

import at.elitezettl.kanban.client.api.TokenSource
import kotlinx.coroutines.flow.StateFlow

/** How this browser gets in: [AuthSession] in Keycloak mode, [OpenSession] in open mode. */
interface ClientSession : TokenSource {

    val state: StateFlow<AuthState>

    /** Gets the session ready: a sign-in in Keycloak mode, nothing in open mode. */
    suspend fun start(): AuthState

    /** Ends the session; open mode has none to end. */
    suspend fun signOut()
}
