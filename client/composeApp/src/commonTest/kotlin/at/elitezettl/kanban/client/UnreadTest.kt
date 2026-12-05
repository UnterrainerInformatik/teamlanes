package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.Examples.board
import at.elitezettl.kanban.client.Examples.card
import at.elitezettl.kanban.client.Examples.lane
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.cards.ReadMarker
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val SINA = "sina.muster@cms-building.at"
private const val ANNA = "anna.berger@cms-building.at"

class UnreadTest {

    @Test
    fun firstUnreadFollowsLaneOrderThenOrderInTheLane() {
        val shown = board(
            lane(null, card(1), card(2, unread = true)),
            lane(SINA, card(3, SINA, unread = true)),
        )
        assertEquals(2, shown.firstUnread()?.id)

        val laterLane = board(lane(null, card(1)), lane(ANNA, card(4, ANNA)), lane(SINA, card(3, SINA, unread = true)))
        assertEquals(3, laterLane.firstUnread()?.id)

        assertNull(board(lane(null, card(1))).firstUnread())
    }

    @Test
    fun openingAnUnreadCardMarksItOnce() {
        val marker = ReadMarker()
        val shown = board(lane(null, card(1, unread = true)))

        assertEquals(1, marker.toMark(shown, 1))
        assertNull(marker.toMark(shown, 1), "same snapshot, same card")
    }

    @Test
    fun readCardOpensWithoutAMark() {
        assertNull(ReadMarker().toMark(board(lane(null, card(1))), 1))
    }

    @Test
    fun snapshotShowingTheOpenCardUnreadMarksItAgain() {
        val marker = ReadMarker()
        marker.toMark(board(lane(null, card(1, unread = true))), 1)
        assertNull(marker.toMark(board(lane(null, card(1))), 1), "the mark arrived")

        assertEquals(1, marker.toMark(board(lane(null, card(1, unread = true))), 1), "someone edited it again")
    }

    @Test
    fun noDialogOrANewCardMarksNothing() {
        val marker = ReadMarker()
        val shown = board(lane(null, card(1, unread = true)))

        assertNull(marker.toMark(shown, null))
        assertNull(marker.toMark(null, 1))
        assertNull(marker.toMark(shown, 99), "card no longer on the board")
    }

    @Test
    fun reopeningTheSameCardOnTheSameSnapshotMarksAgain() {
        val marker = ReadMarker()
        val shown = board(lane(null, card(1, unread = true)))
        marker.toMark(shown, 1)
        marker.toMark(shown, null)

        assertEquals(1, marker.toMark(shown, 1))
    }

    @Test
    fun markReadPostsToTheReadEndpoint() = runTest {
        var seen: Pair<HttpMethod, String>? = null
        val api = KanbanApi(
            mockClient {
                seen = it.method to it.url.encodedPath
                respond("", HttpStatusCode.NoContent)
            },
            "http://host",
            FakeTokens(),
        )

        api.markRead(42)

        assertEquals(HttpMethod.Post to "/api/cards/42/read", seen)
    }
}
