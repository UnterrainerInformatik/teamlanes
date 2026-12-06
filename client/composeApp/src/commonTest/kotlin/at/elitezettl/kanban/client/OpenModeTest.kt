package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.PERSON_HEADER
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.auth.AccessConfig
import at.elitezettl.kanban.client.auth.OpenSession
import at.elitezettl.kanban.client.auth.PersonChoice
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.PeopleChange
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The client in open mode: access configuration, the person header, the person choice and the people. */
class OpenModeTest {

    @Test
    fun accessInKeycloakMode() {
        val access = AccessConfig.parse(
            """{"mode":"keycloak","oidcUrl":"https://auth.example/realms/elite","clientId":"cms-kanban"}""",
        )
        assertFalse(access.open)
        assertEquals("https://auth.example/realms/elite", access.oidcUrl)
        assertEquals("cms-kanban", access.clientId)
    }

    @Test
    fun accessInOpenMode() {
        val access = AccessConfig.parse("""{"mode":"open","oidcUrl":null,"clientId":null}""")
        assertTrue(access.open)
        assertNull(access.oidcUrl)
    }

    @Test
    fun accessNamesTheDefaultBoard() {
        val access = AccessConfig.parse("""{"mode":"open","oidcUrl":null,"clientId":null,"defaultBoard":"dahoam"}""")
        assertEquals("dahoam", access.board)
    }

    @Test
    fun accessWithoutDefaultBoardFallsBackToCms() {
        val access = AccessConfig.parse("""{"mode":"open","oidcUrl":null,"clientId":null}""")
        assertNull(access.defaultBoard)
        assertEquals("cms", access.board)
    }

    @Test
    fun accessWithUnknownModeOrMissingOidcFails() {
        assertFailsWith<IllegalArgumentException> { AccessConfig.parse("""{"mode":"opne"}""") }
        assertFailsWith<IllegalArgumentException> { AccessConfig.parse("""{"mode":"keycloak","oidcUrl":null}""") }
        assertFailsWith<Exception> { AccessConfig.parse("<html></html>") }
    }

    @Test
    fun openModeSendsThePersonAndNoToken() = runTest {
        val choice = PersonChoice(MemoryPreferences()).apply { choose("anna-berger") }
        var headers: Headers? = null
        val api = KanbanApi(mockClient { headers = it.headers; json(Examples.BOARD) }, "http://host", OpenSession(choice))

        api.board(BoardView("cms"))

        assertNull(headers!![HttpHeaders.Authorization])
        assertEquals("anna-berger", headers!![PERSON_HEADER])
    }

    @Test
    fun guestSendsNeitherPersonNorToken() = runTest {
        var headers: Headers? = null
        val api = KanbanApi(
            mockClient { headers = it.headers; json(Examples.BOARD) },
            "http://host",
            OpenSession(PersonChoice(MemoryPreferences())),
        )

        api.board(BoardView("cms"))

        assertNull(headers!![HttpHeaders.Authorization])
        assertNull(headers!![PERSON_HEADER])
    }

    @Test
    fun keycloakModeSendsNoPerson() = runTest {
        var headers: Headers? = null
        val api = KanbanApi(mockClient { headers = it.headers; json(Examples.BOARD) }, "http://host", FakeTokens())

        api.board(BoardView("cms"))

        assertEquals("Bearer token-1", headers!![HttpHeaders.Authorization])
        assertNull(headers!![PERSON_HEADER])
    }

    @Test
    fun choiceIsStoredPerBrowser() {
        val preferences = MemoryPreferences()
        PersonChoice(preferences).choose("anna-berger")
        assertEquals("anna-berger", preferences.get(PersonChoice.PERSON_KEY))
        assertEquals("anna-berger", PersonChoice(preferences).current.value)
        PersonChoice(preferences).choose(null)
        assertNull(preferences.get(PersonChoice.PERSON_KEY))
    }

    @Test
    fun choosingAPersonReloadsMeAndTheBoard() = runTest {
        val choice = PersonChoice(MemoryPreferences())
        val opened = mutableListOf<String?>()
        val session = OpenSession(choice)
        val stream = SnapshotStream { _, _, _, _ ->
            opened += session.person()
            awaitCancellation()
        }
        val store = BoardStore(
            KanbanApi(
                mockClient(StandardTestDispatcher(testScheduler)) { json(me(it.headers[PERSON_HEADER])) },
                "http://host",
                session,
            ),
            EventLoop(stream, session),
            backgroundScope,
            choice,
        ).apply { open(BoardView("cms")) }
        runCurrent()

        store.choosePerson("anna-berger")
        runCurrent()

        assertEquals(listOf(null, "anna-berger"), opened)
        assertEquals("anna-berger", store.me.value?.username)
    }

    @Test
    fun removedPersonIsClearedOnTheNextSnapshot() = runTest {
        val choice = PersonChoice(MemoryPreferences()).apply { choose("max-weber") }
        val snapshots = MutableSharedFlow<BoardDto>()
        val store = openStore(choice, snapshots)
        store.start()
        runCurrent()
        snapshots.emit(Examples.board(Examples.lane(null), Examples.lane("max-weber")))
        runCurrent()
        assertEquals("max-weber", choice.current.value)

        snapshots.emit(Examples.board(Examples.lane(null), Examples.lane("max-weber").copy(active = false)))
        runCurrent()

        assertNull(choice.current.value)
    }

    @Test
    fun personUnknownToTheServerIsClearedAtStart() = runTest {
        val choice = PersonChoice(MemoryPreferences()).apply { choose("max-weber") }
        val store = BoardStore(
            KanbanApi(mockClient(StandardTestDispatcher(testScheduler)) { json(me(null)) }, "http://host", OpenSession(choice)),
            EventLoop({ _, _, _, _ -> awaitCancellation() }, OpenSession(choice)),
            backgroundScope,
            choice,
        )

        store.start()
        runCurrent()

        assertNull(choice.current.value)
    }

    @Test
    fun takenNameIsRefusedInGerman() = runTest {
        val store = BoardStore(
            KanbanApi(
                mockClient { json("""{"status":409,"message":"exists already"}""", HttpStatusCode.Conflict) },
                "http://host",
                OpenSession(PersonChoice(MemoryPreferences())),
            ),
            EventLoop({ _, _, _, _ -> awaitCancellation() }, FakeTokens()),
            backgroundScope,
            PersonChoice(MemoryPreferences()),
        )

        assertEquals(PeopleChange.Refused(StringsEn.peopleNameTaken), store.addPerson("Anna Berger"))
    }

    @Test
    fun emptyNameIsRefusedInGerman() = runTest {
        val store = BoardStore(
            KanbanApi(
                mockClient {
                    json(
                        """{"status":400,"message":"The request is invalid.","fields":{"displayName":"The name must not be empty."}}""",
                        HttpStatusCode.BadRequest,
                    )
                },
                "http://host",
                OpenSession(PersonChoice(MemoryPreferences())),
            ),
            EventLoop({ _, _, _, _ -> awaitCancellation() }, FakeTokens()),
            backgroundScope,
            PersonChoice(MemoryPreferences()),
        )

        assertEquals(PeopleChange.Refused(StringsEn.peopleNameEmpty), store.addPerson(" "))
    }

    @Test
    fun guestLabelAndRemoveConfirmation() {
        assertEquals("Gast", StringsDe.guest)
        assertTrue("2 offenen Karten" in StringsDe.removePersonText("Anna Berger", 2))
    }

    private fun TestScope.openStore(choice: PersonChoice, snapshots: MutableSharedFlow<BoardDto>): BoardStore {
        val session = OpenSession(choice)
        val stream = SnapshotStream { _, _, _, onSnapshot -> snapshots.collect { onSnapshot(it) } }
        return BoardStore(
            KanbanApi(
                mockClient(StandardTestDispatcher(testScheduler)) { json(me(it.headers[PERSON_HEADER])) },
                "http://host",
                session,
            ),
            EventLoop(stream, session),
            backgroundScope,
            choice,
        ).apply { open(BoardView("cms")) }
    }

    private fun me(person: String?): String =
        if (person == null) """{"username":null,"displayName":null,"roles":[]}"""
        else """{"username":"$person","displayName":"$person","roles":[]}"""
}
