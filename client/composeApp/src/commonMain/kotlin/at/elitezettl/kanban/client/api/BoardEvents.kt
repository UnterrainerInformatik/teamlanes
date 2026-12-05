package at.elitezettl.kanban.client.api

import io.ktor.client.HttpClient
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.plugins.sse.SSEClientException
import io.ktor.client.plugins.sse.sse
import io.ktor.http.HttpStatusCode
import io.ktor.sse.ServerSentEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.KSerializer

/** One connection to the board's event stream. */
fun interface SnapshotStream {

    /**
     * Opens the stream of [view] with [token] and calls [onSnapshot] for every `snapshot` event until the server ends the
     * stream (normal return). [onAlive] is called whenever anything arrives (the response, any event, a keepalive
     * comment), so a stream that hangs without ending can be told apart from a quiet board. Throws
     * [StreamRejected] on `401`, [StreamNotFound] on `404` and any other exception on failure.
     */
    suspend fun open(view: BoardView, token: String?, onAlive: () -> Unit, onSnapshot: suspend (BoardDto) -> Unit)
}

/** One connection to the personal board's event stream; like [SnapshotStream], limited to [board] when given. */
fun interface PersonalSnapshotStream {
    suspend fun open(board: String?, token: String?, onAlive: () -> Unit, onSnapshot: suspend (PersonalBoardDto) -> Unit)
}

/** The stream was answered with `401`: the token must be refreshed before the next attempt. */
class StreamRejected : Exception("event stream rejected the token")

/** The stream was answered with `404`: the caller may not see the board (any more), as if it did not exist. */
class StreamNotFound : Exception("event stream of an invisible board")

/**
 * `GET /api/board/events` (and, through [personal], `GET /api/me/board/events`) through Ktor's SSE client, which can send the bearer header (the browser's `EventSource`
 * cannot) and, in open mode, the chosen [person] as `X-Kanban-Person`. Keepalive comments only count as a sign of life; events other than `snapshot` are ignored.
 */
class BoardEvents(
    http: HttpClient,
    private val baseUrl: String,
    private val person: () -> String? = { null },
) : SnapshotStream {

    private val http = http.config {
        install(SSE)
    }

    override suspend fun open(
        view: BoardView,
        token: String?,
        onAlive: () -> Unit,
        onSnapshot: suspend (BoardDto) -> Unit,
    ) {
        connect("/api/board/events?" + view.query(), token, onAlive) { events ->
            dispatchSnapshots(events, onSnapshot)
        }
    }

    /** `GET /api/me/board/events`, limited to [board] when given. */
    val personal = PersonalSnapshotStream { board, token, onAlive, onSnapshot ->
        connect("/api/me/board/events" + personalQuery(board), token, onAlive) { events ->
            dispatch(events, PersonalBoardDto.serializer(), onSnapshot)
        }
    }

    private suspend fun connect(
        path: String,
        token: String?,
        onAlive: () -> Unit,
        handle: suspend (Flow<ServerSentEvent>) -> Unit,
    ) {
        try {
            http.sse(
                baseUrl.trimEnd('/') + path,
                showCommentEvents = true,
                request = { identify(token, person()) },
            ) {
                onAlive()
                handle(incoming.onEach { onAlive() })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SSEClientException) {
            when (e.response?.status) {
                HttpStatusCode.Unauthorized -> throw StreamRejected()
                HttpStatusCode.NotFound -> throw StreamNotFound()
                else -> throw e
            }
        }
    }

    companion object {
        private const val SNAPSHOT = "snapshot"

        /** Decodes every `snapshot` event of [events]; other events and keepalive comments are dropped. */
        suspend fun dispatchSnapshots(events: Flow<ServerSentEvent>, onSnapshot: suspend (BoardDto) -> Unit) =
            dispatch(events, BoardDto.serializer(), onSnapshot)

        /** Decodes every `snapshot` event of [events] with [serializer]; other events and comments are dropped. */
        suspend fun <T> dispatch(
            events: Flow<ServerSentEvent>,
            serializer: KSerializer<T>,
            onSnapshot: suspend (T) -> Unit,
        ) {
            events.collect { event ->
                val data = event.data
                if ((event.event == null || event.event == SNAPSHOT) && !data.isNullOrBlank()) {
                    onSnapshot(kanbanJson.decodeFromString(serializer, data))
                }
            }
        }
    }
}
