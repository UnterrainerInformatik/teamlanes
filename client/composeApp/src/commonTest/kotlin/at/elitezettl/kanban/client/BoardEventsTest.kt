package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardEvents
import io.ktor.sse.ServerSentEvent
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The network side of the stream needs a real engine (Ktor's Js engine); it is verified in the browser. */
class BoardEventsTest {

    @Test
    fun snapshotsAreDecodedAndOtherEventsIgnored() = runTest {
        val events = flowOf(
            ServerSentEvent(comments = "keepalive"),
            ServerSentEvent(data = Examples.BOARD, event = "snapshot"),
            ServerSentEvent(data = "{}", event = "other"),
            ServerSentEvent(data = Examples.BOARD, event = "snapshot"),
        )
        val received = mutableListOf<BoardDto>()
        BoardEvents.dispatchSnapshots(events) { received += it }
        assertEquals(2, received.size)
        assertEquals(listOf("Offen", "Sina Muster"), received[0].lanes.map { it.displayName })
    }
}
