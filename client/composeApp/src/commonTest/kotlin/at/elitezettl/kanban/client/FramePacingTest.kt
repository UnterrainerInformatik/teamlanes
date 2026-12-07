package at.elitezettl.kanban.client

import androidx.compose.runtime.MonotonicFrameClock
import at.elitezettl.kanban.client.season.paceFrames
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FramePacingTest {

    /**
     * A display that refreshes every [vsyncMillis] of virtual time: a frame request waits for the next refresh, and
     * the frame whose number is in [slow] takes [slowMillis] more before its callback runs. Counts the requests.
     */
    private class FakeDisplay(
        private val scope: TestScope,
        private val vsyncMillis: Double,
        private val slow: Set<Int> = emptySet(),
        private val slowMillis: Long = 0L,
    ) : MonotonicFrameClock {
        val frames = mutableListOf<Long>()

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            val now = scope.testScheduler.currentTime
            val next = (floor(now / vsyncMillis) + 1) * vsyncMillis
            delay(ceil(next).toLong() - now)
            if (frames.size in slow) delay(slowMillis)
            val t = scope.testScheduler.currentTime
            frames += t
            return onFrame(t * 1_000_000L)
        }
    }

    private fun TestScope.run(display: FakeDisplay, millis: Long, seen: MutableList<Long> = mutableListOf()): List<Long> {
        val job = launch { paceFrames(display, now = { testScheduler.currentTime.toDouble() }) { seen += it } }
        advanceTimeBy(millis)
        job.cancel()
        return seen
    }

    @Test
    fun atMostThirtyFramesASecondOnAFastDisplay() = runTest {
        val display = FakeDisplay(this, vsyncMillis = 1000.0 / 144)
        run(display, 10_000)
        for (second in 0 until 10) {
            val inSecond = display.frames.count { it in second * 1000L until (second + 1) * 1000L }
            assertTrue(inSecond in 29..30, "second $second had $inSecond frames")
        }
    }

    @Test
    fun evenSpacingOnASixtyHertzDisplay() = runTest {
        val display = FakeDisplay(this, vsyncMillis = 1000.0 / 60)
        run(display, 5_000)
        val gaps = display.frames.zipWithNext { a, b -> b - a }
        assertTrue(gaps.all { it in 16L..51L }, "gaps $gaps")
        assertNear(150, display.frames.size, 1, "frames")
    }

    @Test
    fun noCatchUpBurstAfterASlowFrame() = runTest {
        val display = FakeDisplay(this, vsyncMillis = 1000.0 / 60, slow = setOf(30), slowMillis = 300L)
        run(display, 3_000)
        val gaps = display.frames.zipWithNext { a, b -> b - a }
        val afterSlow = gaps.drop(30).take(10)
        // Right after the slow frame at most one frame comes at once; then the rhythm is 30 a second again
        assertTrue(afterSlow.count { it < 25 } <= 1, "gaps after the slow frame $afterSlow")
        assertTrue(afterSlow.drop(2).all { it in 16L..51L }, "gaps after the slow frame $afterSlow")
    }

    @Test
    fun frameTimeIsTheClocksTime() = runTest {
        val display = FakeDisplay(this, vsyncMillis = 1000.0 / 60)
        val seen = run(display, 1_000)
        assertEquals(display.frames, seen)
    }

    private fun assertNear(expected: Int, actual: Int, tolerance: Int, message: String) {
        assertTrue(abs(expected - actual) <= tolerance, "$message: expected $expected ± $tolerance, was $actual")
    }
}
