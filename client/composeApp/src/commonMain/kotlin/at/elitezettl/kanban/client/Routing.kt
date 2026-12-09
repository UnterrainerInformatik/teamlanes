package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.auth.AccessConfig
import at.elitezettl.kanban.client.auth.Navigator
import at.elitezettl.kanban.client.auth.pageQuery
import at.elitezettl.kanban.client.season.SeasonOverride
import at.elitezettl.kanban.client.season.seasonOverride
import at.elitezettl.kanban.client.done.DoneFilters
import io.ktor.http.decodeURLPart
import io.ktor.http.formUrlEncode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Board names as the server accepts them: 1 to 32 of `a-z`, `0-9` and `-`, not starting with `-`, not reserved. */
object BoardNames {
    private val PATTERN = Regex("[a-z0-9][a-z0-9-]{0,31}")

    /** First path segments the app or the proxy uses itself. */
    val RESERVED = setOf("api", "mcp", "q", "ai", "help", "assets", "boards", PERSONAL_SEGMENT, DONE_SEGMENT)

    fun isValid(name: String): Boolean = PATTERN.matches(name) && name !in RESERVED
}

/** First path segment of the personal board, `/me`. */
const val PERSONAL_SEGMENT = "me"

/** What the address shows. */
sealed interface Route {
    /** `/`: the boards with open cards and a field to open any board. */
    data object BoardList : Route

    /**
     * `/<name>`, with `?kiosk=1` the wall screen's view; [season] is what `?season=` asks of the seasonal decoration.
     */
    data class Board(val name: String, val kiosk: Boolean, val season: SeasonOverride = SeasonOverride.None) : Route

    /** `/done`: the done cards, filtered by [filters] from the address; there is no kiosk view of it. */
    data class Done(val filters: DoneFilters) : Route
    /**
     * `/me`: the person's own lanes with their cards from every board, limited to [board] (`?board=`) when given;
     * [kiosk] only to show that the view is not available there; [season] is what `?season=` asks of the seasonal
     * decoration.
     */
    data class Personal(val board: String?, val kiosk: Boolean, val season: SeasonOverride = SeasonOverride.None) :
        Route

    /** A first path segment that is no board name. */
    data class InvalidBoard(val segment: String) : Route
}

/** The [route] of an address, and the path the address bar should show instead, `null` when it is right as it is. */
data class Resolved(val route: Route, val replacePath: String? = null)

/**
 * The first path segment names the board. A name in uppercase is shown lowercased, further segments are dropped, and
 * the old wall address `/?kiosk=1` becomes the kiosk address of the installation's [defaultBoard], such as
 * `/cms?kiosk=1`.
 */
fun resolve(path: String, query: Map<String, String>, defaultBoard: String): Resolved {
    val kiosk = isKioskMode(query)
    val season = seasonOverride(query)
    val segment = path.trim('/').substringBefore('/')
    if (segment.isEmpty()) {
        return if (kiosk) {
            Resolved(Route.Board(defaultBoard, kiosk = true, season), "/$defaultBoard")
        } else {
            Resolved(Route.BoardList, "/".takeIf { path != "/" })
        }
    }
    val decoded = try {
        segment.decodeURLPart()
    } catch (_: Exception) {
        segment
    }
    val name = decoded.lowercase()
    if (name == DONE_SEGMENT) return Resolved(Route.Done(DoneFilters.of(query)), DONE_PATH.takeIf { it != path })
    if (name == PERSONAL_SEGMENT) {
        val board = query["board"]?.lowercase()?.takeIf { BoardNames.isValid(it) }
        return Resolved(Route.Personal(board, kiosk, season), "/$PERSONAL_SEGMENT".takeIf { it != path })
    }
    if (!BoardNames.isValid(name)) return Resolved(Route.InvalidBoard(decoded))
    return Resolved(Route.Board(name, kiosk, season), "/$name".takeIf { it != path })
}

/** First path segment of the done cards view; a reserved board name. */
const val DONE_SEGMENT = "done"

private const val DONE_PATH = "/$DONE_SEGMENT"

/** The address of the done cards view, filtered to [board] when given (opened from that board). */
fun donePath(board: String? = null): String =
    DONE_PATH + (board?.let { "?" + listOf(DoneFilters.BOARD to it).formUrlEncode() } ?: "")

/** The address of the personal board, limited to [board] when given. */
fun personalPath(board: String?): String = "/$PERSONAL_SEGMENT" + (board?.let { "?board=$it" } ?: "")

/** The address of the board a user typed into `Board öffnen`: trimmed and lowercased. */
fun boardPath(typed: String): String = "/" + typed.trim().lowercase()

/**
 * The current [route], read from the address on [refresh] (after the sign-in, and when the browser goes back or
 * forward). [open] moves to another address of the app without reloading. [defaultBoard] is set from
 * `GET /api/access` before the first [refresh].
 */
class Router(private val navigator: Navigator) {
    private val _route = MutableStateFlow<Route?>(null)
    val route: StateFlow<Route?> = _route.asStateFlow()

    /** The installation's default board, where the old wall address `/?kiosk=1` leads. */
    var defaultBoard: String = AccessConfig.FALLBACK_BOARD

    fun refresh() {
        val query = navigator.query()
        val resolved = resolve(navigator.path(), query, defaultBoard)
        resolved.replacePath?.let { navigator.replaceAddress(it, pageQuery(query)) }
        _route.value = resolved.route
    }

    /**
     * Switches the kiosk view on or off for this page: `kiosk=1` or `kiosk=0` in the address, other parameters kept.
     * Nothing is stored, so another browser never switches by itself.
     */
    fun setKiosk(on: Boolean) {
        val query = navigator.query() + ("kiosk" to if (on) "1" else "0")
        navigator.replaceAddress(navigator.path(), pageQuery(query))
        refresh()
    }

    /**
     * Shows the done cards with [filters]: the address gets them as query parameters, replaced without a new history
     * entry; other parameters (such as the language) stay.
     */
    fun showDone(filters: DoneFilters) {
        val others = navigator.query().filterKeys { it !in DoneFilters.KEYS && it != "kiosk" }
        navigator.replaceAddress(DONE_PATH, pageQuery(others + filters.parameters()))
        _route.value = Route.Done(filters)
    }

    /** Keeps the personal board's filter in the address, `/me?board=…`, without a new history entry. */
    fun setPersonalFilter(board: String?) {
        val query = navigator.query() - "board" + listOfNotNull(board?.let { "board" to it })
        navigator.replaceAddress("/$PERSONAL_SEGMENT", pageQuery(query))
        refresh()
    }

    fun open(path: String) {
        navigator.pushAddress(path)
        refresh()
    }
}
