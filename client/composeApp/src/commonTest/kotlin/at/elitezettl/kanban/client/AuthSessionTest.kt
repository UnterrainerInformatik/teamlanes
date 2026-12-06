package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.auth.AuthSession
import at.elitezettl.kanban.client.auth.AuthState
import at.elitezettl.kanban.client.auth.MemoryTokenStore
import at.elitezettl.kanban.client.auth.Navigator
import at.elitezettl.kanban.client.auth.OidcClient
import at.elitezettl.kanban.client.auth.PendingSignIn
import at.elitezettl.kanban.client.auth.pageQuery
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpStatusCode
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun parseQuery(query: String): Map<String, String> {
    val parameters = parseQueryString(query)
    return parameters.names().associateWith { parameters[it].orEmpty() }
}

class AuthSessionTest {

    private class FakeNavigator(
        private val query: Map<String, String> = emptyMap(),
        private val path: String = "/",
    ) : Navigator {
        override val redirectUri = "http://localhost:8080/"
        val visited = mutableListOf<String>()

        /** Pages opened in a new tab; signing in never opens one. */
        val opened = mutableListOf<String>()

        /** The query and path the address was replaced with, `null` while untouched. */
        var replaced: String? = null
        var replacedPath: String? = null
        override fun path() = replacedPath ?: path
        override fun query() = replaced?.let { parseQuery(it) } ?: query
        override fun replaceAddress(path: String, query: String) {
            replacedPath = path
            replaced = query
        }
        override fun pushAddress(path: String) = error("signing in never pushes an address")
        override fun onAddressChange(listener: () -> Unit) {}
        override fun go(url: String) {
            visited += url
        }
        override fun open(url: String) {
            opened += url
        }
    }

    /** Keycloak stand-in: discovery, and a token endpoint answering [token] per request. */
    private class Realm(
        dispatcher: CoroutineDispatcher,
        var token: (Map<String, String>) -> Pair<HttpStatusCode, String>,
    ) {
        val requests = mutableListOf<Map<String, String>>()
        val http = mockClient(dispatcher) { request ->
            when (request.url.encodedPath) {
                "/realms/elite/.well-known/openid-configuration" -> json(
                    """{"authorization_endpoint":"https://auth/realms/elite/auth",
                       "token_endpoint":"https://auth/realms/elite/token",
                       "end_session_endpoint":"https://auth/realms/elite/logout"}""",
                )
                "/realms/elite/token" -> {
                    val form = (request.body as FormDataContent).formData
                    val values = form.names().associateWith { form[it].orEmpty() }
                    requests += values
                    val (status, body) = token(values)
                    if (status.value >= 500) respondError(status) else json(body, status)
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        val oidc = OidcClient(http, "https://auth/realms/elite", "cms-kanban")
    }

    private fun TestScope.realm(token: (Map<String, String>) -> Pair<HttpStatusCode, String>) =
        Realm(StandardTestDispatcher(testScheduler), token)

    private fun tokens(access: String, refresh: String = "refresh-$access", expiresIn: Int = 300) =
        HttpStatusCode.OK to """{"access_token":"$access","expires_in":$expiresIn,"refresh_token":"$refresh",
            "id_token":"id-$access"}"""

    private fun TestScope.session(realm: Realm, store: MemoryTokenStore, navigator: Navigator) =
        AuthSession(realm.oidc, store, navigator, backgroundScope, now = { testScheduler.currentTime })

    @Test
    fun firstVisitStartsTheSignInWithPkce() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore()
        val navigator = FakeNavigator()
        assertEquals(AuthState.Redirecting, session(realm, store, navigator).start())
        val url = navigator.visited.single()
        assertTrue(navigator.opened.isEmpty(), "the sign-in replaces this page, it opens no tab")
        assertTrue(url.startsWith("https://auth/realms/elite/auth?"), url)
        assertTrue("code_challenge_method=S256" in url, url)
        assertTrue("client_id=cms-kanban" in url, url)
        assertTrue("state=${store.pendingSignIn!!.state}" in url, url)
    }

    @Test
    fun redirectBackExchangesTheCodeAndCleansTheUrl() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore().apply { pendingSignIn = PendingSignIn("verifier", "state-1") }
        val navigator = FakeNavigator(mapOf("code" to "c1", "state" to "state-1", "session_state" to "x"))
        val session = session(realm, store, navigator)
        assertEquals(AuthState.SignedIn, session.start())
        assertEquals("", navigator.replaced)
        assertEquals("authorization_code", realm.requests.single()["grant_type"])
        assertEquals("verifier", realm.requests.single()["code_verifier"])
        assertEquals("refresh-a1", store.refreshToken)
        assertNull(store.pendingSignIn)
        assertEquals("a1", session.accessToken())
    }

    @Test
    fun signInKeepsThePageQueryWithoutOidcParameters() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore()
        val navigator = FakeNavigator(mapOf("kiosk" to "1", "iss" to "old"))
        assertEquals(AuthState.Redirecting, session(realm, store, navigator).start())
        assertEquals("kiosk=1", store.pendingSignIn!!.query)
    }

    @Test
    fun signInKeepsThePathOfTheBoard() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore()
        val navigator = FakeNavigator(mapOf("kiosk" to "1"), path = "/elektrik")
        assertEquals(AuthState.Redirecting, session(realm, store, navigator).start())
        assertEquals("/elektrik", store.pendingSignIn!!.path)
        assertTrue("redirect_uri=http%3A%2F%2Flocalhost%3A8080%2F" in navigator.visited.single(), "redirect to the start")
    }

    @Test
    fun redirectBackRestoresPathAndQuery() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore().apply { pendingSignIn = PendingSignIn("verifier", "state-1", "kiosk=1", "/cms") }
        val navigator = FakeNavigator(mapOf("code" to "c1", "state" to "state-1"))
        assertEquals(AuthState.SignedIn, session(realm, store, navigator).start())
        assertEquals("/cms", navigator.path())
        assertEquals(mapOf("kiosk" to "1"), navigator.query())
        assertEquals(Resolved(Route.Board("cms", kiosk = true)), resolve(navigator.path(), navigator.query(), "cms"))
    }

    @Test
    fun redirectBackRestoresThePageQuery() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore().apply { pendingSignIn = PendingSignIn("verifier", "state-1", "kiosk=1") }
        val navigator = FakeNavigator(
            mapOf("code" to "c1", "state" to "state-1", "session_state" to "x", "iss" to "https://auth/realms/elite"),
        )
        assertEquals(AuthState.SignedIn, session(realm, store, navigator).start())
        assertEquals("kiosk=1", navigator.replaced)
        assertEquals(mapOf("kiosk" to "1"), navigator.query())
        assertTrue(isKioskMode(navigator.query()))
        assertNull(store.pendingSignIn)
    }

    @Test
    fun pageQueryDropsOnlyOidcParameters() {
        val query = mapOf(
            "code" to "c", "state" to "s", "session_state" to "x", "iss" to "i", "kiosk" to "1", "other" to "a b",
        )
        assertEquals("kiosk=1&other=a+b", pageQuery(query))
        assertEquals("", pageQuery(mapOf("code" to "c", "state" to "s")))
    }

    @Test
    fun kioskFlagIsReadFromTheQuery() {
        assertTrue(isKioskMode(mapOf("kiosk" to "1")))
        assertFalse(isKioskMode(emptyMap()))
        assertFalse(isKioskMode(mapOf("kiosk" to "0")))
        assertFalse(isKioskMode(mapOf("kiosk" to "")))
    }

    @Test
    fun wrongStateIsNotExchangedAndStartsANewSignIn() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore().apply { pendingSignIn = PendingSignIn("verifier", "state-1") }
        val navigator = FakeNavigator(mapOf("code" to "c1", "state" to "forged"))
        assertEquals(AuthState.Redirecting, session(realm, store, navigator).start())
        assertTrue(realm.requests.isEmpty())
        assertEquals("", navigator.replaced)
        assertTrue(navigator.visited.single().startsWith("https://auth/realms/elite/auth?"))
    }

    @Test
    fun storedRefreshTokenSignsInWithoutLogin() = runTest {
        val realm = realm { tokens("a1", refresh = "rotated") }
        val store = MemoryTokenStore().apply { refreshToken = "stored" }
        val navigator = FakeNavigator()
        assertEquals(AuthState.SignedIn, session(realm, store, navigator).start())
        assertEquals("stored", realm.requests.single()["refresh_token"])
        assertEquals("rotated", store.refreshToken)
        assertTrue(navigator.visited.isEmpty())
    }

    @Test
    fun invalidGrantClearsTheStoreAndSignsInAgain() = runTest {
        val realm = realm { HttpStatusCode.BadRequest to """{"error":"invalid_grant"}""" }
        val store = MemoryTokenStore().apply { refreshToken = "revoked"; idToken = "id" }
        val navigator = FakeNavigator()
        assertEquals(AuthState.Redirecting, session(realm, store, navigator).start())
        assertNull(store.refreshToken)
        assertNull(store.idToken)
        assertTrue(navigator.visited.single().startsWith("https://auth/realms/elite/auth?"))
    }

    @Test
    fun networkErrorKeepsTheStoredTokenAndRetries() = runTest {
        var down = true
        val realm = realm { if (down) HttpStatusCode.BadGateway to "" else tokens("a1") }
        val store = MemoryTokenStore().apply { refreshToken = "stored" }
        val session = session(realm, store, FakeNavigator())
        val started = async { session.start() }
        runCurrent()
        assertEquals(AuthState.Waiting, session.state.value)
        assertEquals("stored", store.refreshToken)
        advanceTimeBy(1_500)
        assertEquals(AuthState.Waiting, session.state.value)
        down = false
        advanceTimeBy(2_500)
        assertEquals(AuthState.SignedIn, started.await())
        assertEquals("refresh-a1", store.refreshToken)
    }

    @Test
    fun refreshIsScheduledThirtySecondsBeforeExpiry() = runTest {
        var issued = 0
        val realm = realm { issued++; tokens("a$issued", expiresIn = 300) }
        val store = MemoryTokenStore().apply { refreshToken = "stored" }
        val session = session(realm, store, FakeNavigator())
        session.start()
        assertEquals(1, realm.requests.size)
        advanceTimeBy(269_000)
        assertEquals(1, realm.requests.size)
        advanceTimeBy(2_000)
        assertEquals(2, realm.requests.size)
        assertEquals("a2", session.accessToken())
    }

    @Test
    fun parallelUnauthorizedRequestsShareOneRefresh() = runTest {
        var issued = 0
        val realm = realm { issued++; tokens("a$issued") }
        val store = MemoryTokenStore().apply { refreshToken = "stored" }
        val session = session(realm, store, FakeNavigator())
        session.start()
        val api = KanbanApi(
            mockClient { if (it.bearer == "a1") respondError(HttpStatusCode.Unauthorized) else json(Examples.BOARD) },
            "http://host",
            session,
        )
        val boards = List(3) { async { api.board(BoardView("cms")) } }.awaitAll()
        assertEquals(3, boards.size)
        assertEquals(2, realm.requests.size, "one refresh at start, one shared after the 401s")
    }

    @Test
    fun signOutClearsTheStoreAndEndsTheKeycloakSession() = runTest {
        val realm = realm { tokens("a1") }
        val store = MemoryTokenStore().apply { refreshToken = "stored" }
        val navigator = FakeNavigator()
        val session = session(realm, store, navigator)
        session.start()
        session.signOut()
        assertNull(store.refreshToken)
        assertNull(store.idToken)
        val url = navigator.visited.single()
        assertTrue(url.startsWith("https://auth/realms/elite/logout?"), url)
        assertTrue("id_token_hint=id-a1" in url, url)
        assertTrue("post_logout_redirect_uri=http%3A%2F%2Flocalhost%3A8080%2F" in url, url)
    }
}
