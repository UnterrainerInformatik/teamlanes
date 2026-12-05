package at.elitezettl.kanban.client

import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.board.cardBorderWidth
import at.elitezettl.kanban.client.board.dueLabel
import at.elitezettl.kanban.client.board.marksOverdue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardMarkingTest {

    private val normal = Examples.card(1)
    private val high = normal.copy(priority = "high")
    private val parked = normal.copy(priority = "parked", dueDate = null, dueInDays = null)

    @Test
    fun normalCardKeepsTheOldBorders() {
        assertNull(cardBorderWidth(normal, inPersonLane = false))
        assertEquals(2.dp, cardBorderWidth(normal, inPersonLane = true))
        assertEquals(3.dp, cardBorderWidth(normal.copy(overdue = true), inPersonLane = true))
    }

    @Test
    fun highCardBorderIsTwoDpWider() {
        assertEquals(2.dp, cardBorderWidth(high, inPersonLane = false))
        assertEquals(4.dp, cardBorderWidth(high, inPersonLane = true))
        assertEquals(5.dp, cardBorderWidth(high.copy(overdue = true), inPersonLane = false))
    }

    @Test
    fun priorityDecodesWithNormalAsDefault() {
        assertEquals(false, normal.isHigh)
        assertEquals(true, high.isHigh)
    }

    @Test
    fun parkedCardHasNoSolidBorderAndNoOverdueMarking() {
        assertNull(cardBorderWidth(parked, inPersonLane = false))
        assertNull(cardBorderWidth(parked, inPersonLane = true))
        assertNull(cardBorderWidth(parked.copy(overdue = true), inPersonLane = true))
        assertFalse(parked.copy(overdue = true).marksOverdue)
        assertTrue(normal.copy(overdue = true).marksOverdue)
    }

    @Test
    fun parkedCardFooterHasNoDuePart() {
        assertNull(dueLabel(parked, StringsDe))
        assertEquals("noch 3 T.", dueLabel(normal.copy(dueInDays = 3), StringsDe))
        assertEquals("2 T. über", dueLabel(normal.copy(dueInDays = -2), StringsDe))
    }
}
