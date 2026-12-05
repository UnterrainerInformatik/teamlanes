package at.elitezettl.kanban.client

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import at.elitezettl.kanban.client.cards.DragState
import at.elitezettl.kanban.client.cards.DropTarget
import at.elitezettl.kanban.client.cards.LaneKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DragStateTest {

    private val offen = LaneKey(null)
    private val sina = LaneKey("sina")

    /** Offen at x 0..300 with cards 1..3, Sina at x 320..620 with cards 4..5; cards 100 high, 10 apart. */
    private fun layout() = DragState().apply {
        laneBounds(offen, Rect(0f, 0f, 300f, 1000f))
        laneBounds(sina, Rect(320f, 0f, 620f, 1000f))
        listOf(1L, 2L, 3L).forEachIndexed { i, id -> cardBounds(id, offen, Rect(10f, 50f + i * 110f, 290f, 150f + i * 110f)) }
        listOf(4L, 5L).forEachIndexed { i, id -> cardBounds(id, sina, Rect(330f, 50f + i * 110f, 610f, 150f + i * 110f)) }
        targetBounds(DropTarget.Done, Rect(0f, 900f, 300f, 1000f))
        targetBounds(DropTarget.Assign, Rect(320f, 900f, 620f, 1000f))
    }

    private val card1 = Examples.card(1, null, position = 0)
    private val card3 = Examples.card(3, null, position = 2)

    @Test
    fun betweenFirstAndSecondCardOfAnotherLaneIsIndexOne() {
        // Sina's card 4 spans y 50..150 (centre 100), card 5 spans 160..260 (centre 210)
        assertEquals(DropTarget.Lane("sina", 1), layout().resolve(card1, Offset(400f, 155f)))
    }

    @Test
    fun topOfALaneIsIndexZero() {
        assertEquals(DropTarget.Lane("sina", 0), layout().resolve(card1, Offset(400f, 20f)))
    }

    @Test
    fun belowTheLastCardIsTheEnd() {
        assertEquals(DropTarget.Lane("sina", 2), layout().resolve(card1, Offset(400f, 800f)))
    }

    @Test
    fun reorderWithinTheLaneIgnoresTheDraggedCard() {
        val state = layout()
        // Third card dragged to the top
        assertEquals(DropTarget.Lane(null, 0), state.resolve(card3, Offset(100f, 60f)))
        // Dropped back below card 2: index 2 among the two others, its own position
        val back = state.resolve(card3, Offset(100f, 300f))
        assertEquals(DropTarget.Lane(null, 2), back)
        assertTrue(state.isNoOp(card3, back!!))
    }

    @Test
    fun doneAndAssignTargetsWinOverTheLaneBelow() {
        val state = layout()
        assertEquals(DropTarget.Done, state.resolve(card1, Offset(100f, 950f)))
        assertEquals(DropTarget.Assign, state.resolve(card1, Offset(400f, 950f)))
    }

    @Test
    fun outsideEveryTargetIsNothing() {
        assertNull(layout().resolve(card1, Offset(310f, 400f)))
        assertNull(layout().resolve(card1, Offset(700f, 400f)))
    }

    @Test
    fun dropOutsideEndsTheDragWithoutTarget() {
        val state = layout()
        state.start(card1, Offset(100f, 100f))
        state.moveBy(Offset(600f, 0f))
        assertNull(state.end())
        assertNull(state.card)
    }

    @Test
    fun dragFollowsThePointer() {
        val state = layout()
        state.start(card1, Offset(100f, 100f))
        assertEquals(Offset(90f, 50f), state.grip)
        state.moveBy(Offset(300f, 60f))
        assertEquals(card1 to DropTarget.Lane("sina", 1), state.end())
    }

    @Test
    fun orphanWithoutDragDoesNothing() {
        val drag = layout()
        drag.orphan()
        assertFalse(drag.orphaned)
    }

    @Test
    fun orphanedDragStillResolvesAndEndResets() {
        val drag = layout()
        drag.start(card1, Offset(100f, 100f))
        drag.orphan()
        assertTrue(drag.orphaned)
        drag.moveBy(Offset(0f, 850f))
        assertEquals(card1 to DropTarget.Done, drag.end())
        assertFalse(drag.orphaned)
        assertNull(drag.card)
    }
}
