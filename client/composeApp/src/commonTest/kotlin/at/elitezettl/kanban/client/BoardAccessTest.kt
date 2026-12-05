package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.board.AccessChange
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.canChangeAccess
import at.elitezettl.kanban.client.board.restrictToMembers
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Role-protected boards: roles and marks from the server, creating and changing access, and the person picker. */
class BoardAccessTest {

    private val offen = LaneDto(LaneKind.OPEN, displayName = "Offen")
    private val anna = LaneDto(LaneKind.PERSON, username = "anna", displayName = "Anna Berger", quickPickRank = 1)
    private val sina = LaneDto(LaneKind.PERSON, username = "sina", displayName = "Sina Muster", quickPickRank = 2)

    private fun TestScope.store(http: HttpClient, texts: Strings = StringsDe): BoardStore {
        val tokens = FakeTokens()
        val stream = SnapshotStream { _, _, _, _ -> awaitCancellation() }
        return BoardStore(KanbanApi(http, "http://host", tokens), EventLoop(stream, tokens), backgroundScope) { texts }
    }

    private fun error(status: Int, fields: String = "") =
        """{"status":$status,"message":"refused"${if (fields.isEmpty()) "" else ""","fields":$fields"""}}"""

    @Test
    fun meAndBoardsCarryRoles() = runTest {
        val me = KanbanApi(mockClient { json("""{"username":"g","boardRoles":["accounting","cms"]}""") }, "http://host",
            FakeTokens()).me()
        val boards = KanbanApi(mockClient { json("""[{"name":"accounting","role":"accounting"},{"name":"cms"}]""") },
            "http://host", FakeTokens()).boards()

        assertEquals(listOf("accounting", "cms"), me.boardRoles)
        assertEquals(listOf("accounting", null), boards.map { it.role })
    }

    @Test
    fun pickerKeepsOffenAndTheHolders() {
        assertEquals(listOf(offen, anna), restrictToMembers(listOf(offen, anna, sina), listOf("anna", "georg")))
    }

    @Test
    fun peopleOfAProtectedBoardAreOnlyItsHolders() = runTest {
        val store = store(
            mockClient {
                when (it.url.encodedPath) {
                    "/api/lanes" -> json(
                        """[{"kind":"OPEN","displayName":"Offen"},
                           {"kind":"PERSON","username":"anna","displayName":"Anna Berger","quickPickRank":1},
                           {"kind":"PERSON","username":"sina","displayName":"Sina Muster","quickPickRank":2}]""",
                    )
                    else -> json("""{"board":"accounting","role":"accounting","members":["anna"]}""")
                }
            },
        )
        store.open(BoardView("accounting"))
        store.show(BoardDto(lanes = emptyList(), board = "accounting", role = "accounting"))

        store.loadPeople()

        assertEquals(listOf(null, "anna"), store.people.value?.map { it.username })
    }

    @Test
    fun newProtectedBoardSetsTheRole() = runTest {
        var method: HttpMethod? = null
        var path: String? = null
        var body: String? = null
        val store = store(
            mockClient {
                method = it.method
                path = it.url.encodedPath
                body = (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                json("""{"board":"accounting","role":"accounting","members":["g"]}""")
            },
        )

        assertEquals(AccessChange.Done, store.createBoard("accounting", "accounting"))
        assertEquals(HttpMethod.Put, method)
        assertEquals("/api/boards/accounting/access", path)
        assertEquals("""{"role":"accounting"}""", body)
    }

    @Test
    fun newPublicBoardIsOnlyStored() = runTest {
        var path: String? = null
        val store = store(
            mockClient {
                path = it.url.encodedPath
                json("""{"name":"lager","openCardCount":0}""", HttpStatusCode.Created)
            },
        )

        assertEquals(AccessChange.Done, store.createBoard("lager", null))
        assertEquals("/api/boards/lager", path)
    }

    @Test
    fun makingPublicSendsAnExplicitNull() = runTest {
        var body: String? = null
        val store = store(
            mockClient {
                body = (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                json("""{"board":"accounting","members":[]}""")
            },
        )

        store.setAccess("accounting", null)

        assertEquals("""{"role":null}""", body)
    }

    @Test
    fun refusalsAreShownInTheInterfaceLanguage() = runTest {
        suspend fun refusal(status: HttpStatusCode, body: String, texts: Strings = StringsDe) =
            store(mockClient { json(body, status) }, texts).createBoard("cms", "accounting")

        assertEquals(AccessChange.Refused(StringsDe.accessHasCards),
            refusal(HttpStatusCode.Conflict, error(409, """{"board":"has cards"}""")))
        assertEquals(AccessChange.Refused(StringsDe.accessRoleNotHeld),
            refusal(HttpStatusCode.BadRequest, error(400, """{"role":"not yours"}""")))
        assertEquals(AccessChange.Refused(StringsEn.accessInvalidName),
            refusal(HttpStatusCode.BadRequest, error(400, """{"board":"invalid"}"""), StringsEn))
        assertEquals(AccessChange.Refused(StringsDe.accessNotFound), refusal(HttpStatusCode.NotFound, error(404)))
        assertEquals("Nur ein Board ohne Karten kann geschützt werden.", StringsDe.accessHasCards)
        assertEquals("Nur für Rolle accounting", StringsDe.onlyForRoleNamed("accounting"))
    }

    @Test
    fun accessEntryOnlyWhereTheCallerMayChangeIt() {
        val protectedBoard = BoardDto(lanes = emptyList(), board = "accounting", role = "accounting", focus = true)
        val emptyPublic = BoardDto(lanes = emptyList(), board = "neu", focus = false)
        val busyPublic = BoardDto(lanes = emptyList(), board = "cms", focus = true)

        assertTrue(canChangeAccess(protectedBoard, emptyList()))
        assertTrue(canChangeAccess(emptyPublic, listOf("accounting")))
        assertFalse(canChangeAccess(emptyPublic, emptyList()))
        assertFalse(canChangeAccess(busyPublic, listOf("accounting")))
        assertFalse(canChangeAccess(null, listOf("accounting")))
    }
}
