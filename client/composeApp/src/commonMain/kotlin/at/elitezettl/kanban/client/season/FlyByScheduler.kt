package at.elitezettl.kanban.client.season

import kotlin.random.Random

/**
 * When the fly-bys of a season cross the header: one at a time, each [MIN_GAP_MILLIS] to [MAX_GAP_MILLIS] after the
 * previous one ended (the first that long after [start]), taken in turn, each lasting [MIN_DURATION_MILLIS] to
 * [MAX_DURATION_MILLIS]. Call [update] with a non-decreasing time each frame and read [active], [index] and
 * [progress]; it allocates nothing.
 */
class FlyByScheduler(
    private val count: Int,
    start: Long,
    private val random: Random = Random.Default,
    private val minGap: Long = MIN_GAP_MILLIS,
    private val maxGap: Long = MAX_GAP_MILLIS,
) {
    private var nextStart = start + gap()
    private var duration = duration()
    private var turn = 0

    /** Whether a fly-by is under way at the time of the last [update]. */
    var active = false
        private set

    /** Which fly-by, 0 until [count] - 1. */
    var index = 0
        private set

    /** How far it has come, 0 at the start to 1 at the end. */
    var progress = 0f
        private set

    fun update(now: Long) {
        if (count == 0) {
            active = false
            return
        }
        while (now >= nextStart + duration) {
            nextStart += duration + gap()
            duration = duration()
            turn = (turn + 1) % count
        }
        active = now >= nextStart
        index = turn
        progress = if (active) (now - nextStart).toFloat() / duration else 0f
    }

    private fun gap() = minGap + random.nextLong(maxGap - minGap + 1)

    private fun duration() = MIN_DURATION_MILLIS + random.nextLong(MAX_DURATION_MILLIS - MIN_DURATION_MILLIS + 1)

    companion object {
        const val MIN_GAP_MILLIS = 120_000L
        const val MAX_GAP_MILLIS = 180_000L
        const val MIN_DURATION_MILLIS = 10_000L
        const val MAX_DURATION_MILLIS = 20_000L
    }
}
