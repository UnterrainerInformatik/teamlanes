package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.DoneCardsDto
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.kanbanJson
import at.elitezettl.kanban.client.auth.Navigator
import at.elitezettl.kanban.client.done.DONE_PAGE_SIZE
import at.elitezettl.kanban.client.done.DoneFilters
import at.elitezettl.kanban.client.done.DoneNotice
import at.elitezettl.kanban.client.done.DoneStore
import at.elitezettl.kanban.client.done.filterDateText
import at.elitezettl.kanban.client.done.parseFilterDate
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.parseQueryString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DoneCardsTest {

    @Test
    fun requestCarriesTheFiltersAndThePage() = runTest {
        var seen: HttpRequestData? = null
        val api = KanbanApi(
            mockClient { seen = it; json(page(listOf(doneCard(9, "Kassa Lidl")), total = 37)) },
            "http://host",
            FakeTokens(),
        )

        val page = api.doneCards(DoneFilters(board = "elektrik", q = "lidl kassa", from = "2026-11-01"), 50, 100)

        val request = seen!!
        assertEquals("/api/cards/done", request.url.encodedPath)
        assertEquals(
            listOf("board" to "elektrik", "q" to "lidl kassa", "from" to "2026-11-01", "limit" to "50", "offset" to "100"),
            request.url.parameters.entries().flatMap { (key, values) -> values.map { key to it } },
        )
        assertEquals(37, page.total)
        assertEquals("sina.muster@cms-building.at", page.cards.single().lastAssignee)
        assertEquals("Sina Muster", page.cards.single().lastAssigneeName)
    }

    @Test
    fun doneAddressResolvesToTheViewWithItsFilters() {
        assertEquals(
            Resolved(Route.Done(DoneFilters(board = "elektrik", q = "lidl"))),
            resolve("/done", mapOf("board" to "elektrik", "q" to "lidl"), "cms"),
        )
        assertEquals(
            Resolved(Route.Done(DoneFilters(assignee = "sina.muster@cms-building.at", from = "2026-11-23"))),
            resolve("/done", mapOf("assignee" to "sina.muster@cms-building.at", "from" to "2026-11-23"), "cms"),
        )
    }

    @Test
    fun kioskIsIgnoredAndBadValuesAreDropped() {
        assertEquals(Resolved(Route.Done(DoneFilters())), resolve("/done", mapOf("kiosk" to "1"), "cms"))
        assertEquals(
            Resolved(Route.Done(DoneFilters()), "/done"),
            resolve("/DONE/", mapOf("board" to "api", "from" to "gestern", "to" to "2026-13-01", "q" to "  "), "cms"),
        )
        assertFalse(BoardNames.isValid("done"))
    }

    @Test
    fun menuAddressCarriesTheBoard() {
        assertEquals("/done?board=elektrik", donePath("elektrik"))
        assertEquals("/done", donePath())
    }

    @Test
    fun filtersReplaceTheAddressAndKeepOtherParameters() {
        val navigator = AddressNavigator("/done", mapOf("lang" to "de", "kiosk" to "1", "q" to "alt"))
        val router = Router(navigator)

        router.showDone(DoneFilters(board = "elektrik", q = "lidl"))

        assertEquals("/done", navigator.path)
        assertEquals(listOf("lang" to "de", "board" to "elektrik", "q" to "lidl"), navigator.queryPairs())
        assertEquals(0, navigator.pushes)
        assertEquals(Route.Done(DoneFilters(board = "elektrik", q = "lidl")), router.route.value)
    }

    @Test
    fun dateFieldsTakeTheCardDialogsFormat() {
        assertEquals(CalendarDay(2026, 11, 1), parseFilterDate("01.11.2026", 2026).getOrThrow())
        assertEquals(CalendarDay(2026, 11, 30), parseFilterDate("30.11.26", 2025).getOrThrow())
        assertEquals(CalendarDay(2026, 12, 24), parseFilterDate("24.12.", 2026).getOrThrow())
        assertNull(parseFilterDate("  ", 2026).getOrThrow())
        assertTrue(parseFilterDate("31.11.2026", 2026).isFailure)
        assertTrue(parseFilterDate("gestern", 2026).isFailure)
        assertEquals("01.11.2026", filterDateText("2026-11-01"))
        assertEquals("", filterDateText(null))
    }

    @Test
    fun storeLoadsPagesAndAppendsMore() = runTest {
        val offsets = mutableListOf<String?>()
        val cards = (120 downTo 1).map { doneCard(it.toLong(), "Karte $it") }
        val api = KanbanApi(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                when (request.url.encodedPath) {
                    "/api/cards/done" -> {
                        val offset = request.url.parameters["offset"]!!.toInt()
                        offsets += request.url.parameters["offset"]
                        json(page(cards.drop(offset).take(DONE_PAGE_SIZE), total = cards.size))
                    }
                    "/api/boards" -> json("""[{"name":"cms"}]""")
                    else -> json("[]")
                }
            },
            "http://host",
            FakeTokens(),
        )
        val store = DoneStore(api, backgroundScope)

        store.open(DoneFilters())
        runCurrent()
        assertEquals(50, store.list.value!!.cards.size)
        assertTrue(store.list.value!!.hasMore)
        store.loadMore()
        runCurrent()
        store.loadMore()
        runCurrent()

        val list = store.list.value!!
        assertEquals(120, list.cards.size)
        assertEquals(120L, list.cards.first().id)
        assertFalse(list.hasMore)
        assertEquals(listOf<String?>("0", "50", "100"), offsets)
        assertEquals(listOf("cms"), store.boards.value)
        store.open(DoneFilters())
        runCurrent()
        assertEquals(3, offsets.size, "the same filters do not load again")
    }

    @Test
    fun reopenRemovesTheCardAndOffersItsBoard() = runTest {
        val api = KanbanApi(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                when {
                    request.method == HttpMethod.Post -> json(kanbanJson.encodeToString(CardDto.serializer(), doneCard(9, "Kassa Lidl")))
                    request.url.encodedPath == "/api/cards/done" ->
                        json(page(listOf(doneCard(9, "Kassa Lidl"), doneCard(7, "Rechnung")), total = 2))
                    else -> json("[]")
                }
            },
            "http://host",
            FakeTokens(),
        )
        val store = DoneStore(api, backgroundScope) { StringsDe }
        store.open(DoneFilters())
        runCurrent()

        store.reopen(store.list.value!!.cards.first())

        assertEquals(listOf(7L), store.list.value!!.cards.map { it.id })
        assertEquals(1, store.list.value!!.total)
        assertEquals(DoneNotice("Wieder offen: Kassa Lidl", "elektrik"), store.notices.first())
    }

    @Test
    fun failedReopenIsShownAndReloads() = runTest {
        var loads = 0
        val api = KanbanApi(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                when {
                    request.method == HttpMethod.Post ->
                        json("""{"status":409,"message":"Card 9 is open."}""", HttpStatusCode.Conflict)
                    request.url.encodedPath == "/api/cards/done" -> {
                        loads++
                        json(page(if (loads == 1) listOf(doneCard(9, "Kassa Lidl")) else emptyList(), total = 2 - loads))
                    }
                    else -> json("[]")
                }
            },
            "http://host",
            FakeTokens(),
        )
        val store = DoneStore(api, backgroundScope) { StringsDe }
        store.open(DoneFilters())
        runCurrent()

        store.reopen(store.list.value!!.cards.single())
        runCurrent()

        assertEquals(DoneNotice("Die Karte ist bereits wieder offen."), store.notices.first())
        assertEquals(2, loads)
        assertEquals(emptyList(), store.list.value!!.cards)
    }

    @Test
    fun invertedRangeAsksNothing() = runTest {
        var requests = 0
        val api = KanbanApi(
            mockClient(StandardTestDispatcher(testScheduler)) { requests++; json("[]") },
            "http://host",
            FakeTokens(),
        )
        val store = DoneStore(api, backgroundScope)
        val filters = DoneFilters(from = "2026-12-05", to = "2026-12-01")

        store.open(filters)
        runCurrent()

        assertTrue(filters.rangeInvalid)
        assertFalse(DoneFilters(from = "2026-12-01", to = "2026-12-01").rangeInvalid)
        assertEquals(emptyList(), store.list.value!!.cards)
        assertFalse(store.list.value!!.loading)
        assertEquals(2, requests, "only the boards and the people for the menus")
    }

    private fun doneCard(id: Long, title: String) = CardDto(
        id = id,
        text = title,
        title = title,
        board = "elektrik",
        ageDays = 3,
        done = true,
        createdAt = "2026-11-15T08:12:00Z",
        createdBy = "georg.huber@cms-building.at",
        createdByName = "Georg Huber",
        doneAt = "2026-12-03T10:00:00Z",
        doneBy = "georg.huber@cms-building.at",
        lastAssignee = "sina.muster@cms-building.at",
        lastAssigneeName = "Sina Muster",
    )

    private fun page(cards: List<CardDto>, total: Int) =
        kanbanJson.encodeToString(DoneCardsDto.serializer(), DoneCardsDto(cards, total))

    /** Records how the router changes the address. */
    private class AddressNavigator(var path: String, private var query: Map<String, String>) : Navigator {
        override val redirectUri = "http://localhost:8080/"
        var pushes = 0
        private var rawQuery: String? = null

        fun queryPairs(): List<Pair<String, String>> =
            parseQueryString(rawQuery.orEmpty()).entries().flatMap { (key, values) -> values.map { key to it } }

        override fun path() = path
        override fun query() = query
        override fun replaceAddress(path: String, query: String) {
            this.path = path
            rawQuery = query
            this.query = parseQueryString(query).entries().associate { it.key to it.value.first() }
        }
        override fun pushAddress(path: String) {
            pushes++
        }
        override fun onAddressChange(listener: () -> Unit) {}
        override fun go(url: String) {}
        override fun open(url: String) {}
    }
}
