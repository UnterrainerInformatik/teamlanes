package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.Change
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.MoveRequest
import at.elitezettl.kanban.client.api.UpdateCardRequest
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class KanbanApiTest {

    @Test
    fun sendsTheBearerToken() = runTest {
        val tokens = FakeTokens()
        var seen: String? = null
        val api = KanbanApi(mockClient { seen = it.bearer; json(Examples.BOARD) }, "http://host", tokens)
        assertEquals(2, api.board(BoardView("cms")).lanes.size)
        assertEquals("token-1", seen)
        assertEquals(0, tokens.refreshes)
    }

    @Test
    fun sendsTheInterfaceLanguage() = runTest {
        var language = "es"
        val seen = mutableListOf<String?>()
        val api = KanbanApi(
            mockClient { seen += it.headers[HttpHeaders.AcceptLanguage]; json(Examples.BOARD) },
            "http://host",
            FakeTokens(),
        ) { language }
        api.board(BoardView("cms"))
        language = "fr"
        api.board(BoardView("elite"))
        assertEquals(listOf<String?>("es", "fr"), seen)
    }

    @Test
    fun unauthorizedRefreshesOnceAndRetries() = runTest {
        val tokens = FakeTokens()
        val seen = mutableListOf<String?>()
        val api = KanbanApi(
            mockClient {
                seen += it.bearer
                if (it.bearer == "token-1") respondError(HttpStatusCode.Unauthorized) else json(Examples.BOARD)
            },
            "http://host",
            tokens,
        )
        api.board(BoardView("cms"))
        assertEquals(listOf<String?>("token-1", "token-2"), seen)
        assertEquals(1, tokens.refreshes)
        assertEquals(0, tokens.signIns)
    }

    @Test
    fun secondUnauthorizedRequestsSignIn() = runTest {
        val tokens = FakeTokens()
        var calls = 0
        val api = KanbanApi(mockClient { calls++; respondError(HttpStatusCode.Unauthorized) }, "http://host", tokens)
        assertFailsWith<ApiException.SignInRequired> { api.board(BoardView("cms")) }
        assertEquals(2, calls)
        assertEquals(1, tokens.refreshes)
        assertEquals(1, tokens.signIns)
    }

    @Test
    fun failedRefreshRequestsSignIn() = runTest {
        val tokens = FakeTokens(canRefresh = false)
        val api = KanbanApi(mockClient { respondError(HttpStatusCode.Unauthorized) }, "http://host", tokens)
        assertFailsWith<ApiException.SignInRequired> { api.me() }
        assertEquals(1, tokens.signIns)
    }

    @Test
    fun errorsAreTyped() = runTest {
        val api = KanbanApi(
            mockClient {
                when (it.url.encodedPath) {
                    "/api/cards" -> json(Examples.ERROR, HttpStatusCode.BadRequest)
                    "/api/cards/1/done" -> json("""{"status":409,"message":"Card 1 is already done."}""", HttpStatusCode.Conflict)
                    "/api/cards/2" -> json("""{"status":404,"message":"No card 2."}""", HttpStatusCode.NotFound)
                    else -> respond("", HttpStatusCode.ServiceUnavailable)
                }
            },
            "http://host",
            FakeTokens(),
        )
        val invalid = assertFailsWith<ApiException.Invalid> {
            api.create(at.elitezettl.kanban.client.api.CreateCardRequest("", null))
        }
        assertEquals(mapOf("text" to "The text must not be empty."), invalid.fields)
        assertEquals("Card 1 is already done.", assertFailsWith<ApiException.Conflict> { api.done(1) }.message)
        assertIs<ApiException.NotFound>(assertFailsWith<ApiException> { api.card(2) })
        assertEquals(503, assertFailsWith<ApiException.Failed> { api.lanes() }.status)
    }

    @Test
    fun moveSendsAssigneeAndPositionAndReturnsTheBoard() = runTest {
        var body: String? = null
        var method: HttpMethod? = null
        val api = KanbanApi(
            mockClient {
                method = it.method
                body = (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                json(Examples.BOARD)
            },
            "http://host",
            FakeTokens(),
        )
        val board = api.move(42, MoveRequest("sina.muster@cms-building.at", 1))
        assertEquals(HttpMethod.Post, method)
        assertEquals("""{"assignee":"sina.muster@cms-building.at","position":1}""", body)
        assertEquals(2, board.lanes.size)
    }

    @Test
    fun updateSendsAClearedDueDateAsNullAndNoUnchangedAssignee() = runTest {
        var body: String? = null
        var method: HttpMethod? = null
        val api = KanbanApi(
            mockClient {
                method = it.method
                body = (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                json(Examples.CARD)
            },
            "http://host",
            FakeTokens(),
        )
        api.update(42, UpdateCardRequest(text = "Neu", dueDate = Change(null)))
        assertEquals(HttpMethod.Patch, method)
        assertEquals("""{"text":"Neu","dueDate":null}""", body)
    }
}
