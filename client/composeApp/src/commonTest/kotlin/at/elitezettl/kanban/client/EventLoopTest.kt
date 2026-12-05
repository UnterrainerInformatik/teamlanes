package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.api.StreamNotFound
import at.elitezettl.kanban.client.api.StreamRejected
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val VIEW = BoardView("cms")

class EventLoopTest {

    private val board = Examples.board(Examples.lane(null))

    /** What one scripted connection can do. */
    private class Connection(val alive: () -> Unit, val snapshot: suspend (BoardDto) -> Unit) {
        /** Stays open for [millis] and sends a keepalive every 25 s like the server, then ends normally. */
        suspend fun openFor(millis: Long) {
            var left = millis
            while (left > 0) {
                val step = minOf(left, 25_000)
                delay(step)
                left -= step
                alive()
            }
        }
    }

    /** Plays [script] connection by connection (the last entry repeats) and records time and token of each. */
    private class ScriptedStream(
        private val scope: TestScope,
        private val script: List<suspend Connection.() -> Unit>,
    ) : SnapshotStream {
        val attempts = mutableListOf<Long>()
        val tokens = mutableListOf<String?>()
        override suspend fun open(
            view: BoardView,
            token: String?,
            onAlive: () -> Unit,
            onSnapshot: suspend (BoardDto) -> Unit,
        ) {
            attempts += scope.testScheduler.currentTime
            tokens += token
            script[(attempts.size - 1).coerceAtMost(script.lastIndex)](Connection(onAlive, onSnapshot))
        }
    }

    private val fail: suspend Connection.() -> Unit = { error("connection refused") }

    @Test
    fun backoffGrowsToThirtySeconds() = runTest {
        val stream = ScriptedStream(this, listOf(fail))
        val job = launch { EventLoop(stream, FakeTokens()).run(VIEW) {} }
        advanceTimeBy(100_001)
        job.cancel()
        assertEquals(listOf(0L, 1_000, 3_000, 8_000, 18_000, 48_000, 78_000), stream.attempts)
    }

    @Test
    fun backoffStartsOverAfterASnapshot() = runTest {
        val stream = ScriptedStream(
            this,
            listOf(
                fail,
                fail,
                { snapshot(board); openFor(60_000) }, // stream ends when the token expires
                fail,
            ),
        )
        val job = launch { EventLoop(stream, FakeTokens()).run(VIEW) {} }
        advanceTimeBy(70_000)
        job.cancel()
        // 0 fails, +1 s, fails, +2 s, snapshot and 60 s open, then +1 s (reset), fails, +2 s
        assertEquals(listOf(0L, 1_000, 3_000, 64_000, 66_000), stream.attempts)
    }

    @Test
    fun everySnapshotIsHandedOver() = runTest {
        val second = Examples.board(Examples.lane(null, Examples.card(1)))
        val stream = ScriptedStream(this, listOf({ snapshot(board); snapshot(second); awaitCancellation() }))
        val received = mutableListOf<BoardDto>()
        val job = launch { EventLoop(stream, FakeTokens()).run(VIEW) { received += it } }
        runCurrent()
        job.cancel()
        assertEquals(listOf(board, second), received)
    }

    @Test
    fun outdatedAfterTenSecondsWithoutStreamAndClearedBySnapshot() = runTest {
        var up = false
        val stream = ScriptedStream(
            this,
            listOf({ if (up) { snapshot(board); awaitCancellation() } else error("down") }),
        )
        val loop = EventLoop(stream, FakeTokens())
        val job = launch { loop.run(VIEW) {} }
        advanceTimeBy(9_999)
        assertFalse(loop.outdated.value)
        advanceTimeBy(2)
        assertTrue(loop.outdated.value)
        up = true
        advanceTimeBy(30_000)
        assertFalse(loop.outdated.value)
        job.cancel()
    }

    @Test
    fun shortReconnectShowsNoIndicator() = runTest {
        val stream = ScriptedStream(this, listOf({ snapshot(board); openFor(300_000) }))
        val loop = EventLoop(stream, FakeTokens())
        val job = launch { loop.run(VIEW) {} }
        advanceTimeBy(1_000_000)
        assertFalse(loop.outdated.value)
        job.cancel()
    }

    @Test
    fun silentStreamIsAbandonedAndMarkedOutdated() = runTest {
        // Network gone: the first stream stays open but nothing arrives any more; the second one is healthy
        val stream = ScriptedStream(this, listOf({ snapshot(board); awaitCancellation() }, { snapshot(board); openFor(300_000) }))
        val loop = EventLoop(stream, FakeTokens())
        val job = launch { loop.run(VIEW) {} }
        advanceTimeBy(59_999)
        assertFalse(loop.outdated.value)
        assertEquals(1, stream.attempts.size)
        advanceTimeBy(2)
        assertTrue(loop.outdated.value)
        advanceTimeBy(1_000)
        assertEquals(listOf(0L, 61_000), stream.attempts)
        assertFalse(loop.outdated.value)
        job.cancel()
    }

    @Test
    fun hangingConnectCountsAsSilent() = runTest {
        val stream = ScriptedStream(this, listOf({ awaitCancellation() }))
        val loop = EventLoop(stream, FakeTokens())
        val job = launch { loop.run(VIEW) {} }
        advanceTimeBy(60_001)
        assertTrue(loop.outdated.value)
        advanceTimeBy(1_000)
        assertEquals(2, stream.attempts.size)
        job.cancel()
    }

    @Test
    fun rejectedStreamRefreshesTheTokenBeforeReconnecting() = runTest {
        val tokens = FakeTokens()
        val stream = ScriptedStream(
            this,
            listOf({ throw StreamRejected() }, { snapshot(board); awaitCancellation() }),
        )
        val job = launch { EventLoop(stream, tokens).run(VIEW) {} }
        advanceTimeBy(5_000)
        job.cancel()
        assertEquals(listOf<String?>("token-1", "token-2"), stream.tokens)
        assertEquals(1, tokens.refreshes)
    }

    @Test
    fun boardLockedMeanwhileReportsNotFoundAndKeepsTrying() = runTest {
        val shown = mutableListOf<String>()
        val stream = ScriptedStream(
            this,
            listOf({ throw StreamNotFound() }, { snapshot(board); awaitCancellation() }),
        )
        val job = launch { EventLoop(stream, FakeTokens()).run(VIEW, { shown += "gone" }) { shown += "board" } }
        advanceTimeBy(5_000)
        job.cancel()
        assertEquals(listOf("gone", "board"), shown)
    }

    @Test
    fun loopEndsWithSignInWhenTheTokenCannotBeRenewed() = runTest {
        val tokens = FakeTokens(canRefresh = false)
        val stream = ScriptedStream(this, listOf({ throw StreamRejected() }))
        EventLoop(stream, tokens).run(VIEW) {}
        assertEquals(1, tokens.signIns)
        assertEquals(1, stream.attempts.size)
    }
}
