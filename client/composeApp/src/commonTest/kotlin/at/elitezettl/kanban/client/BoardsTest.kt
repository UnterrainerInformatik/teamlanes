package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.auth.Navigator
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.Outcome
import at.elitezettl.kanban.client.board.isGreyed
import at.elitezettl.kanban.client.board.showsBoardBadge
import at.elitezettl.kanban.client.season.Season
import at.elitezettl.kanban.client.season.SeasonOverride
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestData
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Boards in the web client: routing by path, the open board in requests, the look of cards of other boards. */
class BoardsTest {

    @Test
    fun startAddressIsTheBoardList() {
        assertEquals(Resolved(Route.BoardList), resolve("/", emptyMap(), "cms"))
    }

    @Test
    fun boardByAddress() {
        assertEquals(Resolved(Route.Board("elektrik", kiosk = false)), resolve("/elektrik", emptyMap(), "cms"))
        assertEquals(Resolved(Route.Board("cms", kiosk = true)), resolve("/cms", mapOf("kiosk" to "1"), "cms"))
        assertEquals(Resolved(Route.Board("halle-2", kiosk = false)), resolve("/halle-2", emptyMap(), "cms"))
    }

    @Test
    fun uppercaseAddressIsLowered() {
        assertEquals(Resolved(Route.Board("elektrik", kiosk = false), "/elektrik"), resolve("/Elektrik", emptyMap(), "cms"))
    }

    @Test
    fun trailingSlashAndFurtherSegmentsAreDropped() {
        assertEquals(Resolved(Route.Board("cms", kiosk = false), "/cms"), resolve("/cms/", emptyMap(), "cms"))
        assertEquals(Resolved(Route.Board("cms", kiosk = false), "/cms"), resolve("/cms/x", emptyMap(), "cms"))
    }

    @Test
    fun invalidNames() {
        assertEquals(Route.InvalidBoard("api-test!"), resolve("/api-test!", emptyMap(), "cms").route)
        assertEquals(Route.InvalidBoard("-x"), resolve("/-x", emptyMap(), "cms").route)
        assertEquals(Route.InvalidBoard("api"), resolve("/api", emptyMap(), "cms").route)
        assertEquals(Route.InvalidBoard("über"), resolve("/%C3%BCber", emptyMap(), "cms").route)
        assertEquals(Route.InvalidBoard("a".repeat(33)), resolve("/" + "a".repeat(33), emptyMap(), "cms").route)
    }

    @Test
    fun oldKioskAddressMovesToCms() {
        assertEquals(Resolved(Route.Board("cms", kiosk = true), "/cms"), resolve("/", mapOf("kiosk" to "1"), "cms"))
    }

    @Test
    fun oldKioskAddressMovesToTheConfiguredDefaultBoard() {
        assertEquals(
            Resolved(Route.Board("dahoam", kiosk = true), "/dahoam"),
            resolve("/", mapOf("kiosk" to "1"), "dahoam"),
        )
        assertEquals(Resolved(Route.BoardList), resolve("/", emptyMap(), "dahoam"))
    }

    @Test
    fun typedBoardNameIsLowered() {
        assertEquals("/georg", boardPath(" Georg "))
    }

    @Test
    fun routerCleansTheAddressAndFollowsTheHistory() {
        val navigator = AddressBar("/Elektrik", mapOf("kiosk" to "1"))
        val router = Router(navigator)

        router.refresh()
        assertEquals(Route.Board("elektrik", kiosk = true), router.route.value)
        assertEquals("/elektrik" to "kiosk=1", navigator.replaced)

        router.open("/")
        assertEquals(listOf("/"), navigator.pushed)
        assertEquals(Route.BoardList, router.route.value)
    }

    @Test
    fun personalBoardTakesTheSeasonAndKeepsIt() {
        assertEquals(
            Resolved(Route.Personal(null, kiosk = false, SeasonOverride.Forced(Season.EASTER))),
            resolve("/me", mapOf("season" to "easter"), "cms"),
        )
        val navigator = AddressBar("/ME", mapOf("board" to "cms", "season" to "0"))
        val router = Router(navigator)

        router.refresh()
        assertEquals(Route.Personal("cms", kiosk = false, SeasonOverride.Off), router.route.value)
        assertEquals("/me" to "board=cms&season=0", navigator.replaced)

        router.setPersonalFilter("elektrik")
        assertEquals("/me" to "season=0&board=elektrik", navigator.replaced)
    }

    @Test
    fun oldKioskAddressIsReplaced() {
        val navigator = AddressBar("/", mapOf("kiosk" to "1"))
        Router(navigator).refresh()
        assertEquals("/cms" to "kiosk=1", navigator.replaced)
    }

    @Test
    fun badgeOnEveryForeignCardGreyedOnlyWithFocus() {
        val own = Examples.card(1)
        val foreign = Examples.card(2).copy(board = "elektrik", foreign = true)

        assertFalse(showsBoardBadge(own))
        assertTrue(showsBoardBadge(foreign))
        assertTrue(isGreyed(foreign, focus = true))
        assertFalse(isGreyed(foreign, focus = false))
        assertFalse(isGreyed(own, focus = true))
    }

    @Test
    fun newCardGoesToTheOpenBoard() = runTest {
        val requests = mutableListOf<Pair<HttpRequestData, String>>()
        val store = store(recording(requests) { json(Examples.CARD) }, "elektrik")

        assertEquals(Outcome.Ok, store.create("Zählerkasten", null, null, "normal"))

        assertEquals("""{"text":"Zählerkasten","board":"elektrik"}""", requests.single().second)
    }

    @Test
    fun moveSendsTheOpenBoardAndThePositionInItsView() = runTest {
        val requests = mutableListOf<Pair<HttpRequestData, String>>()
        val store = store(recording(requests) { json(Examples.BOARD.replaceFirst("{", """{"board":"elektrik",""")) }, "elektrik")

        store.move(Examples.card(42), "georg", 0)

        assertEquals("""{"assignee":"georg","position":0,"board":"elektrik"}""", requests.single().second)
    }

    @Test
    fun answerForAnotherBoardIsDropped() = runTest {
        val store = store(mockClient { json(Examples.BOARD) }, "elektrik")

        store.show(Examples.board(Examples.lane(null)))

        assertNull(store.board.value)
    }

    @Test
    fun switchingBoardsReconnects() = runTest {
        val views = mutableListOf<BoardView>()
        val stream = SnapshotStream { view, _, _, _ ->
            views += view
            awaitCancellation()
        }
        val tokens = FakeTokens()
        val store = BoardStore(KanbanApi(mockClient { json("{}") }, "http://host", tokens), EventLoop(stream, tokens), backgroundScope)

        store.open(BoardView("cms", kiosk = true))
        runCurrent()
        store.open(BoardView("cms", kiosk = true))
        store.open(BoardView("elektrik"))
        runCurrent()

        assertEquals(listOf(BoardView("cms", kiosk = true), BoardView("elektrik")), views)
        assertEquals("board=cms&kiosk=1", views[0].query())
        assertEquals("board=elektrik", views[1].query())
    }

    private fun TestScope.store(http: HttpClient, board: String): BoardStore {
        val stream = SnapshotStream { _, _, _, _ -> awaitCancellation() }
        val tokens = FakeTokens()
        return BoardStore(KanbanApi(http, "http://host", tokens), EventLoop(stream, tokens), backgroundScope)
            .apply { open(BoardView(board)) }
    }

    private fun recording(
        requests: MutableList<Pair<HttpRequestData, String>>,
        answer: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData,
    ): HttpClient = mockClient { request ->
        requests += request to ((request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString() ?: "")
        answer(request)
    }

    private class AddressBar(private var path: String, private var query: Map<String, String>) : Navigator {
        var replaced: Pair<String, String>? = null
        val pushed = mutableListOf<String>()
        override val redirectUri = "http://localhost:8080/"
        override fun path() = path
        override fun query() = query
        override fun replaceAddress(path: String, query: String) {
            this.path = path
            replaced = path to query
        }
        override fun pushAddress(path: String) {
            this.path = path
            query = emptyMap()
            pushed += path
        }
        override fun onAddressChange(listener: () -> Unit) {}
        override fun go(url: String) {}
        override fun open(url: String) {}
    }
}
