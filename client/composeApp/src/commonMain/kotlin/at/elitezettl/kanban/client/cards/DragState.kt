package at.elitezettl.kanban.client.cards

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import at.elitezettl.kanban.client.api.CardDto

/** Where a dragged card would land. */
sealed interface DropTarget {
    /** Lane [assignee] (`null` for `Offen`) at the zero-based [index] among the lane's other cards. */
    data class Lane(val assignee: String?, val index: Int) : DropTarget
    data object Done : DropTarget
    data object Assign : DropTarget
}

/** Key of a lane in the drag bookkeeping; `Offen` has no user name. */
data class LaneKey(val assignee: String?)

/**
 * The drag in progress at board level: the card, the pointer in root coordinates and the bounds of every lane,
 * card and drop target as last laid out. [resolve] is pure, so drop target resolution is unit-tested without UI.
 * [laneOf] names the lane a card stands in, as the lanes are keyed: its assignee on the team board, its personal lane
 * on the personal board.
 */
@Stable
class DragState(private val laneOf: (CardDto) -> String? = { it.assignee }) {
    var card by mutableStateOf<CardDto?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set

    /** Offset of the pointer inside the dragged card, so the preview keeps its grip point. */
    var grip by mutableStateOf(Offset.Zero)
        private set

    var startBounds by mutableStateOf(Rect.Zero)
        private set

    /**
     * `true` once the dragged card's own gesture handler is gone (a snapshot removed or moved the card mid-drag);
     * the board then follows the pointer until release, see `orphanedDrag`.
     */
    var orphaned by mutableStateOf(false)
        private set

    val target: DropTarget? get() = card?.let { resolve(it, pointer) }

    private val lanes = mutableStateMapOf<LaneKey, Rect>()
    private val cards = mutableStateMapOf<Long, Pair<LaneKey, Rect>>()
    private val targets = mutableStateMapOf<DropTarget, Rect>()

    fun laneBounds(lane: LaneKey, bounds: Rect) {
        lanes[lane] = bounds
    }

    fun forgetLane(lane: LaneKey) {
        lanes.remove(lane)
    }

    fun cardBounds(card: Long, lane: LaneKey, bounds: Rect) {
        cards[card] = lane to bounds
    }

    fun forgetCard(card: Long) {
        cards.remove(card)
    }

    fun targetBounds(target: DropTarget, bounds: Rect) {
        targets[target] = bounds
    }

    fun forgetTarget(target: DropTarget) {
        targets.remove(target)
    }

    fun start(card: CardDto, pointer: Offset) {
        val bounds = cards[card.id]?.second ?: Rect(pointer, pointer)
        this.card = card
        this.pointer = pointer
        grip = pointer - bounds.topLeft
        startBounds = bounds
        orphaned = false
    }

    /** Hands a running drag over to the board, because the card's gesture handler was disposed. */
    fun orphan() {
        if (card != null) orphaned = true
    }

    fun moveBy(delta: Offset) {
        pointer += delta
    }

    /** Ends the drag and returns where the card was dropped, `null` outside every target. */
    fun end(): Pair<CardDto, DropTarget>? {
        val dragged = card ?: return null
        val result = resolve(dragged, pointer)
        card = null
        orphaned = false
        return result?.let { dragged to it }
    }

    fun cancel() {
        card = null
        orphaned = false
    }

    /**
     * The drop target under [at]: the done and assign targets first (they float above the lanes), then the lane
     * whose bounds contain the point. In a lane, the index is the number of the lane's other cards whose vertical
     * centre lies above the point; the dragged card itself does not count, matching the server's `move`.
     */
    fun resolve(dragged: CardDto, at: Offset): DropTarget? {
        targets.entries.firstOrNull { it.value.contains(at) }?.let { return it.key }
        val lane = lanes.entries.firstOrNull { it.value.contains(at) }?.key ?: return null
        val index = cards.entries
            .filter { (id, placed) -> id != dragged.id && placed.first == lane }
            .count { (_, placed) -> placed.second.center.y < at.y }
        return DropTarget.Lane(lane.assignee, index)
    }

    /**
     * `true` when dropping on [target] would leave the card where it is: its own lane at its index as the board shows
     * it (the number of cards of the lane laid out above it), which differs from its position in the whole lane when
     * the lane holds cards of other boards.
     */
    fun isNoOp(dragged: CardDto, target: DropTarget): Boolean =
        target is DropTarget.Lane && target.assignee == laneOf(dragged) && target.index == shownIndex(dragged)

    private fun shownIndex(dragged: CardDto): Int? {
        val (lane, bounds) = cards[dragged.id] ?: return dragged.position
        return cards.entries.count { (id, placed) ->
            id != dragged.id && placed.first == lane && placed.second.center.y < bounds.center.y
        }
    }
}
