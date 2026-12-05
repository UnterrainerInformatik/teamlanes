package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.board.LaneFit
import at.elitezettl.kanban.client.board.fitCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class LaneFitTest {

    @Test
    fun allNormalWhenTheyFit() {
        // 3 × 100 + 2 × 10 = 320
        val fit = fitCards(320, 10, listOf(100, 100, 100), { fail("compact measured") }, { fail("more measured") })
        assertEquals(LaneFit(compact = false, shown = 3), fit)
    }

    @Test
    fun allCompactWhenOnlyCompactFits() {
        val fit = fitCards(200, 10, listOf(100, 100, 100), { listOf(50, 50, 50) }, { fail("more measured") })
        assertEquals(LaneFit(compact = true, shown = 3), fit)
    }

    @Test
    fun compactWithMoreLineWhenEvenCompactOverflows() {
        // 15 compact cards of 50 with gap 10; more line 20: 4 cards = 230, + 10 + 20 = 260 <= 270; 5 cards would be 320
        val fit = fitCards(270, 10, List(15) { 100 }, { List(15) { 50 } }, { 20 })
        assertEquals(LaneFit(compact = true, shown = 4), fit)
    }

    @Test
    fun onlyTheMoreLineWhenNoCardFits() {
        val fit = fitCards(40, 10, listOf(100, 100), { listOf(50, 50) }, { 20 })
        assertEquals(LaneFit(compact = true, shown = 0), fit)
    }

    @Test
    fun exactFitNeedsNoMoreLine() {
        val fit = fitCards(110, 10, listOf(100, 100), { listOf(50, 50) }, { fail("more measured") })
        assertEquals(LaneFit(compact = true, shown = 2), fit)
    }
}
