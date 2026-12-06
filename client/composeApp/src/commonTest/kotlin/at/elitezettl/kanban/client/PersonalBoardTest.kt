package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardEvents
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.PersonalBoardDto
import at.elitezettl.kanban.client.api.PersonalLaneDto
import at.elitezettl.kanban.client.api.PersonalSnapshotStream
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.api.kanbanJson
import at.elitezettl.kanban.client.board.Notice
import at.elitezettl.kanban.client.board.personalLabel
import at.elitezettl.kanban.client.board.showsBoardBadge
import at.elitezettl.kanban.client.personal.LaneChange
import at.elitezettl.kanban.client.personal.PersonalBoardStore
import at.elitezettl.kanban.client.personal.asBoard
import at.elitezettl.kanban.client.personal.laneIdOf
import at.elitezettl.kanban.client.personal.laneKey
import at.elitezettl.kanban.client.personal.laneKeyOf
import io.ktor.client.HttpClient
import io.ktor.http.HttpStatusCode
import io.ktor.sse.ServerSentEvent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PersonalBoardTest {

    private val lidl = Examples.card(1, "anna", title = "Lidl")
    private val hofer = Examples.card(2, "anna", title = "Hofer")
    private val board = PersonalBoardDto(
        lanes = listOf(
            PersonalLaneDto(10, "Eingang", 0, listOf(lidl.copy(personalLane = "Eingang"), hofer.copy(personalLane = "Eingang"))),
            PersonalLaneDto(11, "In Arbeit", 1),
            PersonalLaneDto(12, "Wartet", 2),
        ),
        boards = listOf("cms"),
        colorIndex = 3,
    )

    private fun TestScope.store(http: HttpClient, snapshots: List<PersonalBoardDto> = listOf(board)): PersonalBoardStore {
        val tokens = FakeTokens()
        val personal = PersonalSnapshotStream { _, _, _, onSnapshot ->
            snapshots.forEach { onSnapshot(it) }
            awaitCancellation()
        }
        val events = EventLoop(SnapshotStream { _, _, _, _ -> awaitCancellation() }, tokens)
        return PersonalBoardStore(KanbanApi(http, "http://host", tokens), events, personal, backgroundScope)
    }

    @Test
    fun personalLaneIsReadFromTheCard() {
        val card = kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD.replace("\"done\"", "\"personalLane\": \"Wartet\", \"done\""))
        assertEquals("Wartet", card.personalLane)
        assertNull(kanbanJson.decodeFromString(CardDto.serializer(), Examples.CARD).personalLane)
    }

    @Test
    fun labelOnTeamCardsButNotOnThePersonalBoard() {
        val card = lidl.copy(personalLane = "Wartet")
        assertEquals("Wartet", personalLabel(card))
        assertNull(personalLabel(card, shown = false))
        assertNull(personalLabel(lidl))
        assertNull(personalLabel(lidl.copy(personalLane = " ")))
    }

    @Test
    fun personalBoardShowsTheBoardBadgeOnEveryCard() {
        assertFalse(showsBoardBadge(lidl))
        assertTrue(showsBoardBadge(lidl, always = true))
        assertTrue(showsBoardBadge(lidl.copy(foreign = true)))
    }

    @Test
    fun personalBoardIsDrawnAsLanesInThePersonsColour() {
        val shown = board.asBoard()
        assertEquals(listOf("Eingang", "In Arbeit", "Wartet"), shown.lanes.map { it.displayName })
        assertEquals(listOf(3, 3, 3), shown.lanes.map { it.colorIndex })
        assertEquals(listOf(2, 0, 0), shown.lanes.map { it.openCardCount })
        assertFalse(shown.focus)
        assertEquals(10L, laneIdOf(shown.lanes[0].username))
        assertEquals(laneKey(10), laneKeyOf(board, lidl))
        assertNull(laneIdOf("anna"))
    }

    @Test
    fun snapshotDecodesFromTheStream() = runTest {
        val json = """{"username":"anna","board":null,"boards":["cms"],"colorIndex":3,"lanes":[
            {"id":10,"name":"Eingang","position":0,"cards":[]}],"generatedAt":"2026-12-04T10:00:00Z"}"""
        var decoded: PersonalBoardDto? = null
        BoardEvents.dispatch(flowOf(ServerSentEvent(json, "snapshot")), PersonalBoardDto.serializer()) { decoded = it }
        assertEquals(listOf("Eingang"), decoded!!.lanes.map { it.name })
        assertEquals(3, decoded!!.colorIndex)
    }

    @Test
    fun openShowsTheStreamsSnapshot() = runTest {
        val store = store(mockClient { json("{}") })
        store.open(null)
        runCurrent()
        assertEquals(board, store.board.value)
    }

    @Test
    fun snapshotForAnotherFilterIsDropped() = runTest {
        val store = store(mockClient { json("{}") }, emptyList())
        store.open("elektrik")
        store.show(board)
        assertNull(store.board.value)
        store.show(board.copy(board = "elektrik"))
        assertEquals("elektrik", store.board.value?.board)
    }

    @Test
    fun moveIsShownAtOnceAndTheAnswerReplacesIt() = runTest {
        val answer = board.copy(generatedAt = "answer")
        var sent: String? = null
        val store = store(
            mockClient { request ->
                sent = request.url.encodedPath + " " + (request.body as io.ktor.http.content.TextContent).text
                json(kanbanJson.encodeToString(PersonalBoardDto.serializer(), answer))
            },
        )
        store.open(null)
        runCurrent()
        val moved = PersonalBoardStore.moved(board, lidl.id, 12, 0)
        assertEquals(listOf("Hofer"), moved.lanes[0].cards.map { it.title })
        assertEquals(listOf("Lidl"), moved.lanes[2].cards.map { it.title })
        assertEquals("Wartet", moved.lanes[2].cards[0].personalLane)

        store.place(lidl, 12, 0)

        assertEquals("/api/me/cards/1/place {\"laneId\":12,\"position\":0}", sent)
        assertEquals(answer, store.board.value)
    }

    @Test
    fun refusedMoveIsUndoneWithANotice() = runTest {
        val store = store(mockClient { json("""{"status":409,"message":"not yours"}""", HttpStatusCode.Conflict) })
        store.open(null)
        runCurrent()

        store.place(lidl, 12, 0)

        assertEquals(board, store.board.value)
        assertEquals(Notice(StringsEn.personalCardNotYours), store.notices.first())
    }

    @Test
    fun moveWithinALaneAndPastTheEnd() {
        val moved = PersonalBoardStore.moved(board, lidl.id, 10, 99)
        assertEquals(listOf("Hofer", "Lidl"), moved.lanes[0].cards.map { it.title })
        assertEquals(board, PersonalBoardStore.moved(board, 999, 10, 0))
        assertEquals(board, PersonalBoardStore.moved(board, lidl.id, 999, 0))
    }

    @Test
    fun takenLaneNameIsRefusedInGerman() = runTest {
        val store = store(mockClient { json("""{"status":409,"message":"taken"}""", HttpStatusCode.Conflict) })
        store.open(null)
        runCurrent()
        assertEquals(LaneChange.Refused(StringsEn.personalLaneRefused), store.addLane("Wartet"))
        assertIs<LaneChange.Refused>(
            store(mockClient { json("""{"status":400,"message":"x","fields":{"name":"empty"}}""", HttpStatusCode.BadRequest) })
                .addLane(" "),
        )
    }

    @Test
    fun filterGoesIntoTheRequests() = runTest {
        var path: String? = null
        val store = store(mockClient { request ->
            path = request.url.encodedPathAndQuery
            json(kanbanJson.encodeToString(PersonalBoardDto.serializer(), board.copy(board = "elektrik")))
        })
        store.open("elektrik")
        store.deleteLane(12)
        assertEquals("/api/me/lanes/12?board=elektrik", path)
        assertEquals("elektrik", store.board.value?.board)
    }

    @Test
    fun meIsThePersonalBoardWithItsFilter() {
        assertEquals(Resolved(Route.Personal(null, kiosk = false)), resolve("/me", emptyMap(), "cms"))
        assertEquals(Resolved(Route.Personal("elektrik", kiosk = false)), resolve("/me", mapOf("board" to "elektrik"), "cms"))
        assertEquals(Resolved(Route.Personal(null, kiosk = true)), resolve("/me", mapOf("kiosk" to "1"), "cms"))
        assertEquals(Resolved(Route.Personal(null, kiosk = false), "/me"), resolve("/ME/x", mapOf("board" to "API"), "cms"))
        assertFalse(BoardNames.isValid("me"))
        assertEquals("/me?board=cms", personalPath("cms"))
        assertEquals("/me", personalPath(null))
    }
}
