package at.elitezettl.kanban.client.season

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

/** 30 decoration frames a second. */
const val DECORATION_FRAME_MILLIS = 1000.0 / 30.0

/**
 * Runs [onFrame] at most once per [intervalMillis], forever: first waits with [delay] until the next slot is due,
 * then asks [clock] for exactly one frame. Waiting outside of a frame request matters: every frame the page asks
 * for renders it, so asking for every display frame and skipping some would still render at display rate.
 *
 * The slots are counted from the first frame, so frames keep an even rhythm. A frame that came late (a slow
 * machine, a hidden tab) does not cause a burst of catch-up frames: the next slot is counted from the late frame.
 * [onFrame] gets the frame time in milliseconds as [clock] reports it; [now] is the monotonic time used for waiting.
 */
suspend fun paceFrames(
    clock: MonotonicFrameClock,
    intervalMillis: Double = DECORATION_FRAME_MILLIS,
    now: () -> Double = monotonicMillis(),
    onFrame: (frameMillis: Long) -> Unit,
) {
    var due = now()
    while (true) {
        val wait = due - now()
        if (wait >= 1.0) delay(wait.toLong())
        clock.withFrameNanos { nanos -> onFrame(nanos / 1_000_000L) }
        val done = now()
        due += intervalMillis
        // Late by a whole slot or more: start counting again from now instead of catching up
        if (due < done) due = done
    }
}

private fun monotonicMillis(): () -> Double {
    val origin = TimeSource.Monotonic.markNow()
    return { origin.elapsedNow().inWholeMicroseconds / 1000.0 }
}
