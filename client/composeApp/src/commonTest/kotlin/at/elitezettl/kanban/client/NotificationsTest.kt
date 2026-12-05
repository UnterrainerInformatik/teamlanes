package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.DEFAULT_BOARD
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.NotificationSettingDto
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.Notice
import at.elitezettl.kanban.client.board.Outcome
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The e-mail notification switch in the store: loaded after sign-in, set with `PUT`, kept on failure. */
class NotificationsTest {

    private fun TestScope.store(http: HttpClient): BoardStore {
        val stream = SnapshotStream { _, _, _, _ -> awaitCancellation() }
        val tokens = FakeTokens()
        return BoardStore(KanbanApi(http, "http://host", tokens), EventLoop(stream, tokens), backgroundScope)
            .apply { open(BoardView(DEFAULT_BOARD)) }
    }

    @Test
    fun loadedAfterSignIn() = runTest {
        val requests = mutableListOf<HttpRequestData>()
        val store = store(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                requests += request
                when (request.url.encodedPath) {
                    "/api/me/notifications" -> json("""{"available":true,"enabled":false}""")
                    else -> json("""{"username":"g"}""")
                }
            },
        )
        store.start()
        runCurrent()

        assertEquals(NotificationSettingDto(available = true, enabled = false), store.notifications.value)
        assertTrue(requests.any { it.url.encodedPath == "/api/me/notifications" && it.method == HttpMethod.Get })
    }

    @Test
    fun switchingSendsPutAndShowsTheAnswer() = runTest {
        var body: String? = null
        val store = store(
            mockClient { request ->
                body = (request.body as? TextContent)?.text
                json("""{"available":true,"enabled":false}""")
            },
        )

        assertEquals(Outcome.Ok, store.setNotifications(false))

        assertEquals("""{"enabled":false}""", body)
        assertEquals(NotificationSettingDto(available = true, enabled = false), store.notifications.value)
    }

    @Test
    fun failedSwitchKeepsTheOldStateAndShowsANotice() = runTest {
        var fail = false
        val store = store(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                when {
                    fail -> json("""{"status":500,"message":"down"}""", HttpStatusCode.InternalServerError)
                    request.url.encodedPath == "/api/me/notifications" -> json("""{"available":true,"enabled":true}""")
                    else -> json("""{"username":"g"}""")
                }
            },
        )
        store.start()
        runCurrent()
        fail = true

        assertEquals(Outcome.Failed, store.setNotifications(false))

        assertEquals(NotificationSettingDto(available = true, enabled = true), store.notifications.value)
        assertEquals(Notice("${StringsEn.noticeFailed} 500: down"), store.notices.first())
    }

    @Test
    fun failedLoadHidesTheSection() = runTest {
        val store = store(
            mockClient(StandardTestDispatcher(testScheduler)) { request ->
                if (request.url.encodedPath == "/api/me/notifications") {
                    json("""{"status":500,"message":"down"}""", HttpStatusCode.InternalServerError)
                } else {
                    json("""{"username":"g"}""")
                }
            },
        )
        store.start()
        runCurrent()

        assertNull(store.notifications.value)
    }
}
