package at.elitezettl.kanban.client.auth

import at.elitezettl.kanban.client.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The person this browser acts for in open mode (`Ich bin …`): a `username`, stored in [preferences] under
 * [PERSON_KEY], or `null` for a guest. Nothing is verified.
 */
class PersonChoice(private val preferences: Preferences) {

    private val _current = MutableStateFlow(preferences.get(PERSON_KEY)?.takeIf { it.isNotBlank() })
    val current: StateFlow<String?> = _current.asStateFlow()

    fun choose(username: String?) {
        preferences.set(PERSON_KEY, username)
        _current.value = username
    }

    companion object {
        const val PERSON_KEY = "kanban.person"
    }
}

/**
 * The session in open mode: no sign-in, no token; every request names the [choice] as `X-Kanban-Person` when there is
 * one. Always signed in.
 */
class OpenSession(val choice: PersonChoice) : ClientSession {

    private val _state = MutableStateFlow<AuthState>(AuthState.SignedIn)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    override suspend fun start(): AuthState = AuthState.SignedIn

    override suspend fun signOut() {}

    override suspend fun accessToken(): String? = null

    override suspend fun refreshAfterRejection(rejected: String?): String? = null

    // An open-mode server never answers 401; there is no login to go to
    override fun requireSignIn() {}

    override fun person(): String? = choice.current.value
}
