package at.elitezettl.kanban.client.cards

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import at.elitezettl.kanban.client.api.CardDto

/**
 * Drags [card] with the mouse as soon as it moves, with touch only after a long press so lanes still scroll by
 * swiping. Positions go to [drag] in root coordinates ([coordinates] is the card's layout); on release [onDrop]
 * gets the target, a release outside every target sends nothing.
 */
fun Modifier.cardDrag(
    card: CardDto,
    drag: DragState,
    coordinates: () -> LayoutCoordinates?,
    onDrop: (CardDto, DropTarget) -> Unit,
): Modifier = pointerInput(card) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start: PointerInputChange = if (down.type == PointerType.Mouse) {
            awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
        } else {
            awaitLongPressOrCancellation(down.id)
        } ?: return@awaitEachGesture
        val layout = coordinates()?.takeIf { it.isAttached } ?: return@awaitEachGesture
        drag.start(card, layout.localToRoot(start.position))
        start.consume()
        var finished = false
        try {
            val completed = drag(start.id) { change ->
                drag.moveBy(change.positionChange())
                change.consume()
            }
            finished = true
            if (completed) drag.drop(onDrop) else drag.cancel()
        } finally {
            // Cancelled because the card left the composition (a snapshot removed or moved it): the board takes over
            if (!finished) drag.orphan()
        }
    }
}

/**
 * Finishes a drag whose card disappeared mid-drag ([DragState.orphaned]): put on the board's root, it sees every
 * pointer event first and, only while orphaned, moves the preview and drops on release. The drop then reaches the
 * server, which answers `404`/`409` for a card that is gone or done, and that answer is shown as a notice.
 */
fun Modifier.orphanedDrag(drag: DragState, onDrop: (CardDto, DropTarget) -> Unit): Modifier = pointerInput(drag) {
    awaitPointerEventScope {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
            if (!drag.orphaned) continue
            if (change.pressed) drag.moveBy(change.positionChangeIgnoreConsumed()) else drag.drop(onDrop)
        }
    }
}

private fun DragState.drop(onDrop: (CardDto, DropTarget) -> Unit) {
    end()?.let { (dropped, target) -> if (!isNoOp(dropped, target)) onDrop(dropped, target) }
}
