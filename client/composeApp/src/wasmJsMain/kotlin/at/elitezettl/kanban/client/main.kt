@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client

import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import at.elitezettl.kanban.client.api.BoardEvents
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.kanbanJson
import at.elitezettl.kanban.client.auth.AccessConfig
import at.elitezettl.kanban.client.auth.AuthSession
import at.elitezettl.kanban.client.auth.BrowserNavigator
import at.elitezettl.kanban.client.auth.BrowserTokenStore
import at.elitezettl.kanban.client.auth.ClientSession
import at.elitezettl.kanban.client.auth.OidcClient
import at.elitezettl.kanban.client.auth.OpenSession
import at.elitezettl.kanban.client.auth.PersonChoice
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.done.DoneStore
import at.elitezettl.kanban.client.personal.PersonalBoardStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.HTMLCanvasElement
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/**
 * Wires the client: [Startup] reads `GET /api/access` (and with it the installation's default language), then the session of the mode ([AuthSession] with the realm's
 * OIDC settings in Keycloak mode, [OpenSession] with the person chosen in this browser in open mode), API, event
 * stream, store and the routing by path. The API is always the page's own origin; the dev server proxies `/api` to the
 * backend. In kiosk mode a [VersionWatcher] reloads the page when `/version.json` names a new client build.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val navigator = BrowserNavigator()
    val preferences = BrowserPreferences()
    val language = LanguageState(preferences, navigator.query()[LANGUAGE_PARAMETER], browserLanguages()) {
        document.documentElement?.setAttribute("lang", it.code)
    }
    if (!hasWebGl2()) {
        // Compose draws through WebGL2; without it Skiko fails with "GLctx is undefined", so say why instead
        document.getElementById("kanban-loading")?.textContent = language.strings.noWebGl
        return
    }
    val scope = MainScope()
    val http = HttpClient(Js)
    val origin = window.location.origin
    val router = Router(navigator)
    navigator.onAddressChange(router::refresh)
    // The wall reloads itself after a client deploy; checked once, as the kiosk flag is never stored
    if (isKioskMode(navigator.query())) {
        scope.launch { VersionWatcher({ fetchVersion(http, origin) }, { window.location.reload() }).run() }
    }
    ComposeViewport(document.body!!) {
        WithFallbackFonts {
            ProvideStrings(language) {
                Startup(preferences, loadAccess = { loadAccess(http, origin, language, router) }) { access ->
                    val wiring = remember(access) {
                        val choice = if (access.open) PersonChoice(preferences) else null
                        val session = if (choice != null) {
                            OpenSession(choice)
                        } else {
                            AuthSession(OidcClient(http, access.oidcUrl!!, access.clientId!!), BrowserTokenStore(), navigator, scope)
                        }
                        val api = KanbanApi(http, origin, session) { language.language.value.code }
                        val events = BoardEvents(http, origin, session::person)
                        document.documentElement?.setAttribute("data-kanban-started", "true")
                        Wiring(
                            session,
                            BoardStore(api, EventLoop(events, session), scope, choice) { language.strings },
                            PersonalBoardStore(api, EventLoop(events, session), events.personal, scope) { language.strings },
                            DoneStore(api, scope) { language.strings },
                        )
                    }
                    App(wiring.session, wiring.store, wiring.done, router, preferences, navigator::open, wiring.personal)
                }
            }
        }
    }
}

/** What [main] builds once per access mode. */
private class Wiring(
    val session: ClientSession,
    val store: BoardStore,
    val personal: PersonalBoardStore,
    val done: DoneStore,
)

/**
 * [fetchAccess], and from its answer the installation's default language into [language] and its default board into
 * [router].
 */
private suspend fun loadAccess(http: HttpClient, origin: String, language: LanguageState, router: Router): AccessConfig =
    fetchAccess(http, origin).also {
        language.setDefault(Language.of(it.defaultLanguage))
        router.defaultBoard = it.board
    }

/** The browser's preferred languages (`navigator.languages`), most preferred first. */
private fun browserLanguages(): List<String> = navigatorLanguages().split(',').filter { it.isNotBlank() }

private fun navigatorLanguages(): String =
    js("(navigator.languages && navigator.languages.length) ? navigator.languages.join(',') : (navigator.language || '')")

/** `GET /api/access`, the first call of the client; throws on any failure so that [Startup] offers a retry. */
private suspend fun fetchAccess(http: HttpClient, origin: String): AccessConfig {
    val response = http.get("$origin/api/access") { header(HttpHeaders.CacheControl, "no-cache") }
    check(response.status == HttpStatusCode.OK) { "GET /api/access answered ${response.status}" }
    return AccessConfig.parse(response.bodyAsText())
}

/** The client build the server names in `/version.json`; `null` on any failure, so the watcher tries again later. */
private suspend fun fetchVersion(http: HttpClient, origin: String): String? = try {
    withTimeoutOrNull(VERSION_TIMEOUT_MILLIS) {
        val response = http.get("$origin/version.json") { header(HttpHeaders.CacheControl, "no-cache") }
        if (response.status != HttpStatusCode.OK) return@withTimeoutOrNull null
        kanbanJson.parseToJsonElement(response.bodyAsText()).jsonObject["version"]?.jsonPrimitive?.contentOrNull
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    // Network error during a deploy, or the dev server's single page instead of JSON
    null
}

private const val VERSION_TIMEOUT_MILLIS = 10_000L

private fun hasWebGl2(): Boolean =
    (document.createElement("canvas") as HTMLCanvasElement).getContext("webgl2") != null
