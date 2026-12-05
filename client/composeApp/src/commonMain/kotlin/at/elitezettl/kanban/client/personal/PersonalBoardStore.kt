package at.elitezettl.kanban.client.personal

import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.StringsEn
import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.PersonalBoardDto
import at.elitezettl.kanban.client.api.PersonalLaneRequest
import at.elitezettl.kanban.client.api.PersonalSnapshotStream
import at.elitezettl.kanban.client.api.PlaceRequest
import at.elitezettl.kanban.client.board.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The outcome of a change to the personal lanes. */
sealed interface LaneChange {
    data object Done : LaneChange

    /** Name taken or empty: [message] is in the interface language, for the dialog. */
    data class Refused(val message: String) : LaneChange

    /** Shown as a [Notice] already. */
    data object Failed : LaneChange
}

/**
 * The personal board at `/me`: the last snapshot the server sent for the open [filter], kept current by the event
 * stream. A card move is shown at once and undone when the server refuses it; every answer of the server replaces the
 * board as it is.
 */
class PersonalBoardStore(
    private val api: KanbanApi,
    private val events: EventLoop,
    private val stream: PersonalSnapshotStream,
    private val scope: CoroutineScope,
    /** The texts of the interface language, read when a notice or refusal is made. */
    private val texts: () -> Strings = { StringsEn },
) {
    private val _board = MutableStateFlow<PersonalBoardDto?>(null)
    val board: StateFlow<PersonalBoardDto?> = _board.asStateFlow()

    private val _filter = MutableStateFlow<String?>(null)

    /** The board the cards are limited to, `null` for all boards. */
    val filter: StateFlow<String?> = _filter.asStateFlow()

    private var open = false
    private var job: Job? = null

    val outdated: StateFlow<Boolean> = events.outdated

    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices: Flow<Notice> = _notices.receiveAsFlow()

    /** Shows the personal board limited to [filter]; opening what is open already changes nothing. */
    fun open(filter: String?) {
        if (open && _filter.value == filter && job?.isActive == true) return
        job?.cancel()
        open = true
        _filter.value = filter
        _board.value = null
        job = scope.launch { events.runPersonal(stream, filter) { show(it) } }
    }

    fun close() {
        job?.cancel()
        job = null
        open = false
        _board.value = null
    }

    /** Replaces the board; a late answer for another filter is dropped. */
    fun show(board: PersonalBoardDto) {
        if (!open || board.board != _filter.value) return
        _board.value = board
    }

    /**
     * Moves [card] to the lane [laneId] at [index] (among the lane's other cards, as shown): shown at once, saved,
     * and undone with a notice when the server refuses.
     */
    suspend fun place(card: CardDto, laneId: Long, index: Int) {
        val before = _board.value ?: return
        _board.value = moved(before, card.id, laneId, index)
        try {
            show(api.place(card.id, PlaceRequest(laneId, index), _filter.value))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (_board.value != null) _board.value = before
            notify(e)
        }
    }

    suspend fun addLane(name: String): LaneChange = changeLane { api.addPersonalLane(name.trim(), _filter.value) }

    suspend fun renameLane(id: Long, name: String): LaneChange =
        changeLane { api.patchPersonalLane(id, PersonalLaneRequest(name = name.trim()), _filter.value) }

    /** Moves the lane to [position] (0-based); the other lanes close up. */
    suspend fun moveLane(id: Long, position: Int) {
        changeLane { api.patchPersonalLane(id, PersonalLaneRequest(position = position), _filter.value) }
    }

    /** Deletes the lane; its cards go to the end of the first remaining lane. */
    suspend fun deleteLane(id: Long) {
        changeLane { api.deletePersonalLane(id, _filter.value) }
    }

    private suspend fun changeLane(command: suspend () -> PersonalBoardDto): LaneChange = try {
        show(command())
        LaneChange.Done
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        when (e) {
            is ApiException.Conflict -> LaneChange.Refused(texts().personalLaneRefused)
            is ApiException.Invalid -> LaneChange.Refused(texts().personalLaneNameInvalid)
            else -> {
                notify(e)
                LaneChange.Failed
            }
        }
    }

    private fun notify(e: ApiException) {
        val text = when (e) {
            is ApiException.SignInRequired -> return
            is ApiException.NotFound -> texts().personalLaneGone
            is ApiException.Conflict -> texts().personalCardNotYours
            is ApiException.Unreachable -> texts().noticeUnreachable
            is ApiException.Invalid -> "${texts().noticeInvalid} ${e.message}"
            is ApiException.Failed -> "${texts().noticeFailed} ${e.status}: ${e.message}"
        }
        _notices.trySend(Notice(text))
    }

    companion object {
        /**
         * [board] with card [cardId] moved to lane [laneId] at [index] among that lane's other cards (past the end
         * means the end); a card or lane the board does not hold leaves it as it is.
         */
        fun moved(board: PersonalBoardDto, cardId: Long, laneId: Long, index: Int): PersonalBoardDto {
            val card = board.lanes.firstNotNullOfOrNull { lane -> lane.cards.firstOrNull { it.id == cardId } }
                ?: return board
            if (board.lanes.none { it.id == laneId }) return board
            return board.copy(
                lanes = board.lanes.map { lane ->
                    val others = lane.cards.filter { it.id != cardId }
                    if (lane.id == laneId) {
                        val target = others.toMutableList()
                        target.add(index.coerceIn(0, target.size), card.copy(personalLane = lane.name))
                        lane.copy(cards = target)
                    } else {
                        lane.copy(cards = others)
                    }
                },
            )
        }
    }
}
