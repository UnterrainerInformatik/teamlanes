package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.DEFAULT_BOARD
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.Notice
import at.elitezettl.kanban.client.board.Outcome
import at.elitezettl.kanban.client.board.SaveResult
import at.elitezettl.kanban.client.cards.CardDraft
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class BoardStoreTest {

    private fun TestScope.store(http: HttpClient, snapshots: List<BoardDto> = emptyList()): BoardStore {
        val stream = SnapshotStream { _, _, _, onSnapshot ->
            snapshots.forEach { onSnapshot(it) }
            awaitCancellation()
        }
        val tokens = FakeTokens()
        return BoardStore(KanbanApi(http, "http://host", tokens), EventLoop(stream, tokens), backgroundScope)
            .apply { open(BoardView(DEFAULT_BOARD)) }
    }

    @Test
    fun snapshotIsShownExactlyInServerOrder() = runTest {
        // Lanes Offen, Sina, Georg; Georg's cards B (older position numbers do not matter) above A
        val b = Examples.card(2, "georg", position = 0, title = "B")
        val a = Examples.card(1, "georg", position = 1, title = "A")
        val snapshot = Examples.board(Examples.lane(null), Examples.lane("sina", Examples.card(3, "sina")), Examples.lane("georg", b, a))
        val store = store(mockClient { json("""{"username":"g"}""") }, listOf(snapshot))
        store.start()
        runCurrent()
        val shown = store.board.value!!
        assertEquals(listOf(null, "sina", "georg"), shown.lanes.map { it.username })
        assertEquals(listOf("B", "A"), shown.lanes[2].cards.map { it.title })
        assertEquals(snapshot, shown)
    }

    @Test
    fun moveShowsTheAnsweredBoard() = runTest {
        val store = store(mockClient { json(Examples.BOARD) })
        assertEquals(Outcome.Ok, store.move(Examples.card(42), "sina.muster@cms-building.at", 0))
        assertEquals(listOf("Offen", "Sina Muster"), store.board.value!!.lanes.map { it.displayName })
    }

    @Test
    fun failedMoveKeepsTheBoardAndShowsANotice() = runTest {
        val before = Examples.board(Examples.lane(null, Examples.card(1)))
        val store = store(mockClient { json("""{"status":409,"message":"done"}""", HttpStatusCode.Conflict) })
        store.show(before)
        assertEquals(Outcome.Failed, store.move(Examples.card(1), "sina", 0))
        assertEquals(before, store.board.value)
        assertEquals(Notice(StringsEn.noticeAlreadyDone), store.notices.first())
    }

    @Test
    fun finishOffersUndo() = runTest {
        val store = store(mockClient { json(Examples.CARD) })
        assertEquals(Outcome.Ok, store.finish(Examples.card(42, title = "Lidl")))
        assertEquals(Notice("${StringsEn.noticeDone} Lidl", 42), store.notices.first())
    }

    @Test
    fun reopenOfAnOpenCardIsANotice() = runTest {
        val store = store(mockClient { json("""{"status":409,"message":"open"}""", HttpStatusCode.Conflict) })
        assertEquals(Outcome.Failed, store.reopen(42))
        assertEquals(Notice(StringsEn.noticeAlreadyOpen), store.notices.first())
    }

    @Test
    fun validationErrorGoesBackToTheDialog() = runTest {
        val store = store(mockClient { json(Examples.ERROR, HttpStatusCode.BadRequest) })
        val outcome = store.create("", null, null, "normal")
        assertIs<Outcome.Invalid>(outcome)
        assertEquals("The text must not be empty.", outcome.fields["text"])
    }

    @Test
    fun deletedBoardLeavesTheReloadedList() = runTest {
        val requests = mutableListOf<String>()
        val store = store(mockClient {
            requests += "${it.method.value} ${it.url.encodedPath}"
            if (it.method == HttpMethod.Delete) respond("", HttpStatusCode.NoContent)
            else json("""[{"name":"cms","openCardCount":2,"myOpenCardCount":0,"deletable":false}]""")
        })
        store.deleteBoard("lager")
        assertEquals(listOf("DELETE /api/boards/lager", "GET /api/boards"), requests)
        assertEquals(listOf("cms"), store.boards.value!!.map { it.name })
        assertEquals(false, store.boards.value!!.single().deletable)
    }

    @Test
    fun refusedBoardDeleteIsANoticeAndReloads() = runTest {
        val store = store(mockClient {
            if (it.method == HttpMethod.Delete) json("""{"status":409,"message":"open cards"}""", HttpStatusCode.Conflict)
            else json("""[{"name":"cms","openCardCount":0},{"name":"lager","openCardCount":1,"deletable":false}]""")
        })
        store.deleteBoard("lager")
        assertEquals(Notice(StringsEn.noticeBoardNotEmpty), store.notices.first())
        assertEquals(listOf(1, 0), store.boards.value!!.reversed().map { it.openCardCount })
        assertEquals(listOf(false, false), store.boards.value!!.map { it.deletable })
    }

    @Test
    fun goneCardIsANotice() = runTest {
        val store = store(mockClient { json("""{"status":404,"message":"gone"}""", HttpStatusCode.NotFound) })
        assertEquals(Outcome.Failed, store.delete(Examples.card(7)))
        assertEquals(Notice(StringsEn.noticeNotFound), store.notices.first())
    }

    @Test
    fun updateSendsOnlyChangedFields() = runTest {
        var body = ""
        val store = store(mockClient {
            body = (it.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes().decodeToString()
            json(Examples.CARD)
        })
        val card = Examples.card(42, assignee = "sina@x", title = "Alt").copy(dueDate = "2026-11-20")
        store.update(card, CardDraft("Neu", "2026-11-20", "normal", "sina@x"))
        assertEquals("""{"text":"Neu"}""", body)
        store.update(card, CardDraft("Alt", null, "normal", "sina@x"))
        assertEquals("""{"dueDate":null}""", body)
        store.update(card, CardDraft("Alt", "2026-11-27", "normal", "georg@x"))
        assertEquals("""{"dueDate":"2026-11-27","assignee":"georg@x"}""", body)
        store.update(card, CardDraft("Alt", "2026-11-20", "normal", null))
        assertEquals("""{"assignee":null}""", body)
        store.update(card, CardDraft("Alt", "2026-11-20", "high", "sina@x"))
        assertEquals("""{"priority":"high"}""", body)
        store.update(card.copy(priority = "high"), CardDraft("Alt", "2026-11-20", "normal", "sina@x"))
        assertEquals("""{"priority":"normal"}""", body)
        store.update(card, CardDraft("Alt", "2026-11-17", "normal", "sina@x"))
        assertEquals("""{"dueDate":"2026-11-17"}""", body)
    }

    @Test
    fun parkingSendsAnEmptyDueDate() = runTest {
        var body = ""
        val store = store(mockClient {
            body = (it.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes().decodeToString()
            json(Examples.CARD)
        })
        val card = Examples.card(42, assignee = "sina@x", title = "Alt").copy(dueDate = "2026-11-20")
        store.update(card, CardDraft("Alt", null, "parked", "sina@x"))
        assertEquals("""{"dueDate":null,"priority":"parked"}""", body)

        val parked = card.copy(priority = "parked", dueDate = null)
        store.update(parked, CardDraft("Alt", "2026-11-27", "normal", "sina@x"))
        assertEquals("""{"dueDate":"2026-11-27","priority":"normal"}""", body)
        store.update(parked, CardDraft("Alt", null, "normal", "sina@x"))
        assertEquals("""{"priority":"normal"}""", body)
    }

    @Test
    fun createSendsTheDueDate() = runTest {
        var body = ""
        val store = store(mockClient {
            body = (it.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes().decodeToString()
            json(Examples.CARD, HttpStatusCode.Created)
        })
        store.create("Anruf", "sina@x", "2026-11-20", "normal")
        assertEquals("""{"text":"Anruf","assignee":"sina@x","dueDate":"2026-11-20","board":"cms"}""", body)
        store.create("Anruf", null, null, "normal")
        assertEquals("""{"text":"Anruf","board":"cms"}""", body)
        store.create("Server Halle 2 steht", null, null, "high")
        assertEquals("""{"text":"Server Halle 2 steht","priority":"high","board":"cms"}""", body)
    }

    @Test
    fun updateAnswersWithTheSavedCard() = runTest {
        var requests = 0
        val store = store(mockClient {
            requests++
            json(Examples.CARD)
        })
        val card = Examples.card(42, assignee = "sina@x", title = "Alt").copy(dueDate = "2026-11-20")

        val unchanged = store.update(card, CardDraft("Alt", "2026-11-20", "normal", "sina@x"))
        assertEquals(SaveResult.Saved(card), unchanged)
        assertEquals(0, requests)

        val changed = store.update(card, CardDraft("Neu", "2026-11-20", "normal", "sina@x"))
        assertIs<SaveResult.Saved>(changed)
        assertEquals(42, changed.card.id)
        assertEquals(1, requests)
    }

    @Test
    fun rejectedUpdateNamesTheField() = runTest {
        val store = store(mockClient { json(Examples.ERROR, HttpStatusCode.BadRequest) })
        val card = Examples.card(42, title = "Alt")
        val result = store.update(card, CardDraft("", card.dueDate, "normal", card.assignee))
        assertIs<SaveResult.Invalid>(result)
        assertEquals("The text must not be empty.", result.outcome.fields["text"])
    }

    @Test
    fun failedFetchIsAFailedSaveWithANotice() = runTest {
        // The browser engine throws kotlin.Error when the network is down
        val store = store(mockClient { throw Error("Fail to fetch") })
        val card = Examples.card(42, title = "Alt")
        assertEquals(SaveResult.Failed, store.update(card, CardDraft("Neu", card.dueDate, "normal", card.assignee)))
        assertEquals(Notice(StringsEn.noticeUnreachable), store.notices.first())
    }
}
