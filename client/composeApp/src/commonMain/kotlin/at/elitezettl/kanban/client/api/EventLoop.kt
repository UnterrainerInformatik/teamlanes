package at.elitezettl.kanban.client.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the event stream open: connect, hand every snapshot to the caller, and on any end of the stream wait the
 * back-off, refresh the token if needed and connect again. The back-off grows 1, 2, 5, 10, 30 s on repeated failures
 * and starts over after a snapshot. [outdated] turns `true` when no stream has delivered a snapshot for
 * [outdatedAfter] and `false` again with the next snapshot.
 *
 * A stream that stays open without any sign of life (no event, no keepalive) for [idleTimeout] counts as dead,
 * because a dropped network or a hung server does not end it: it is abandoned, [outdated] turns `true` at once (the
 * board has not been confirmed for that long) and the loop connects again. The server sends a keepalive every 25 s.
 */
class EventLoop(
    private val stream: SnapshotStream,
    private val tokens: TokenSource,
    private val backoff: List<Duration> = BACKOFF,
    private val outdatedAfter: Duration = 10.seconds,
    private val idleTimeout: Duration = 60.seconds,
) {
    private val _outdated = MutableStateFlow(false)
    val outdated: StateFlow<Boolean> = _outdated.asStateFlow()

    /**
     * Keeps the stream of [view] open; runs until cancelled or until the token cannot be renewed (a sign-in has then
     * been started). [onNotFound] is called whenever the stream is answered with `404` (the board was locked with a
     * role the caller does not hold); the loop keeps trying with the back-off.
     */
    suspend fun run(view: BoardView, onNotFound: () -> Unit = {}, onSnapshot: suspend (BoardDto) -> Unit) =
        keepOpen({ token, onAlive, snapshot -> stream.open(view, token, onAlive, snapshot) }, onSnapshot, onNotFound)

    /**
     * Keeps the personal board's stream ([personal], limited to [board] when given) open, with the same back-off,
     * token refresh and [outdated] rules as [run].
     */
    suspend fun runPersonal(
        personal: PersonalSnapshotStream,
        board: String?,
        onSnapshot: suspend (PersonalBoardDto) -> Unit,
    ) = keepOpen({ token, onAlive, snapshot -> personal.open(board, token, onAlive, snapshot) }, onSnapshot)

    /** The loop of [run] for any stream: [open] connects once with a token and returns when the stream ends. */
    private suspend fun <T> keepOpen(
        open: suspend (token: String?, onAlive: () -> Unit, onSnapshot: suspend (T) -> Unit) -> Unit,
        onSnapshot: suspend (T) -> Unit,
        onNotFound: () -> Unit = {},
    ) = coroutineScope {
        var watchdog: Job? = null
        fun startWatchdog() {
            if (watchdog?.isActive == true) return
            watchdog = launch {
                delay(outdatedAfter)
                _outdated.value = true
            }
        }
        var failures = 0
        var token: String? = null
        var rejected = false
        startWatchdog()
        while (true) {
            try {
                token = if (rejected) {
                    tokens.refreshAfterRejection(token) ?: run {
                        tokens.requireSignIn()
                        watchdog?.cancel()
                        return@coroutineScope
                    }
                } else {
                    tokens.accessToken()
                }
                rejected = false
                openGuarded(open, token) { snapshot: T ->
                    failures = 0
                    watchdog?.cancel()
                    _outdated.value = false
                    onSnapshot(snapshot)
                }
            } catch (_: StreamIdle) {
                watchdog?.cancel()
                _outdated.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: StreamRejected) {
                rejected = true
            } catch (_: StreamNotFound) {
                onNotFound()
            } catch (_: Exception) {
                // Network error, server gone or token endpoint unreachable: retry after the back-off
            }
            startWatchdog()
            delay(backoff[failures.coerceAtMost(backoff.lastIndex)])
            failures++
        }
    }

    /** [open] that throws [StreamIdle] when nothing arrives for [idleTimeout], connecting included. */
    private suspend fun <T> openGuarded(
        open: suspend (token: String?, onAlive: () -> Unit, onSnapshot: suspend (T) -> Unit) -> Unit,
        token: String?,
        onSnapshot: suspend (T) -> Unit,
    ) = coroutineScope {
        val alive = Channel<Unit>(Channel.CONFLATED)
        val guard = launch {
            while (true) {
                withTimeoutOrNull(idleTimeout) { alive.receive() } ?: throw StreamIdle()
            }
        }
        try {
            open(token, { alive.trySend(Unit) }, onSnapshot)
        } finally {
            guard.cancel()
        }
    }

    /** No sign of life from an open stream for the idle timeout. */
    private class StreamIdle : Exception("event stream silent")

    companion object {
        val BACKOFF = listOf(1.seconds, 2.seconds, 5.seconds, 10.seconds, 30.seconds)
    }
}
