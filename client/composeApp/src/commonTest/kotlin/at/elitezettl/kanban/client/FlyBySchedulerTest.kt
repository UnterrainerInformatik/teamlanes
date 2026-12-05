package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.season.FlyByScheduler
import at.elitezettl.kanban.client.season.FlyByScheduler.Companion.MAX_DURATION_MILLIS
import at.elitezettl.kanban.client.season.FlyByScheduler.Companion.MAX_GAP_MILLIS
import at.elitezettl.kanban.client.season.FlyByScheduler.Companion.MIN_DURATION_MILLIS
import at.elitezettl.kanban.client.season.FlyByScheduler.Companion.MIN_GAP_MILLIS
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlyBySchedulerTest {

    /** One fly-by as seen frame by frame (33 ms) with a fake clock. */
    private data class Run(val index: Int, val start: Long, val end: Long)

    private fun runs(count: Int, seed: Int, millis: Long): List<Run> {
        val scheduler = FlyByScheduler(count, start = 0L, random = Random(seed))
        val result = mutableListOf<Run>()
        var current: Run? = null
        var t = 0L
        while (t <= millis) {
            scheduler.update(t)
            if (scheduler.active) {
                assertTrue(scheduler.progress in 0f..1f)
                val run = current
                if (run == null || run.index != scheduler.index || t - run.end > 100) {
                    run?.let(result::add)
                    current = Run(scheduler.index, t, t)
                } else {
                    current = run.copy(end = t)
                }
            } else {
                current?.let(result::add)
                current = null
            }
            t += 33
        }
        current?.let(result::add)
        return result
    }

    @Test
    fun gapsAndDurations() {
        for (seed in 0 until 20) {
            // The last one may be cut off by the end of the simulated hour
            val runs = runs(2, seed, 3_600_000L).dropLast(1)
            assertTrue(runs.first().start in MIN_GAP_MILLIS..MAX_GAP_MILLIS + 33, "first start ${runs.first().start}")
            runs.forEach { assertTrue(it.end - it.start in MIN_DURATION_MILLIS - 66..MAX_DURATION_MILLIS) }
            runs.zipWithNext().forEach { (a, b) ->
                assertTrue(b.start - a.end in MIN_GAP_MILLIS..MAX_GAP_MILLIS + 66, "gap ${b.start - a.end}")
            }
        }
    }

    @Test
    fun takenInTurn() {
        val runs = runs(2, 7, 3_600_000L)
        assertEquals(runs.indices.map { it % 2 }, runs.map { it.index })
    }

    @Test
    fun threeToFourInTenMinutes() {
        for (seed in 0 until 50) {
            val count = runs(2, seed, 600_000L).size
            assertTrue(count in 3..4, "seed $seed: $count fly-bys")
        }
    }

    @Test
    fun progressRunsFromZeroToOne() {
        val scheduler = FlyByScheduler(1, start = 0L, random = Random(1))
        var t = 0L
        while (!scheduler.active) {
            scheduler.update(t)
            t += 10
        }
        assertTrue(scheduler.progress < 0.01f)
        var last = scheduler.progress
        while (scheduler.active) {
            assertTrue(scheduler.progress >= last)
            last = scheduler.progress
            scheduler.update(t)
            t += 10
        }
        assertTrue(last > 0.99f)
    }

    @Test
    fun noFlyBysWithoutAny() {
        val scheduler = FlyByScheduler(0, start = 0L)
        scheduler.update(1_000_000L)
        assertFalse(scheduler.active)
    }
}
