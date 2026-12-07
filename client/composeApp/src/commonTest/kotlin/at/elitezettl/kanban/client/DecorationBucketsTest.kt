package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.season.PHASES
import at.elitezettl.kanban.client.season.phaseAt
import at.elitezettl.kanban.client.season.spriteKey
import at.elitezettl.kanban.client.season.spritePixels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Phase selection and sprite cache keys of the seasonal decoration's cached pictures. */
class DecorationBucketsTest {

    @Test
    fun phaseFollowsTheTimeAndWraps() {
        val period = 2f
        assertEquals(0, phaseAt(0f, period))
        assertEquals(1, phaseAt(0.25f, period))
        assertEquals(PHASES - 1, phaseAt(1.99f, period))
        assertEquals(0, phaseAt(2f, period))
        assertEquals(phaseAt(0.6f, period), phaseAt(0.6f + 10 * period, period))
        // An offset shifts the motion, negative times wrap into range
        assertEquals(phaseAt(0.75f, period), phaseAt(0.25f, period, offset = 0.5f))
        assertTrue(phaseAt(-0.3f, period) in 0 until PHASES)
        // A still motif has one picture only
        assertEquals(0, phaseAt(123f, 0f))
    }

    @Test
    fun everyPhaseComesUpInOnePeriod() {
        val period = 0.628f
        val seen = (0 until 300).map { phaseAt(it * period / 300f, period) }.toSet()
        assertEquals((0 until PHASES).toSet(), seen)
    }

    @Test
    fun spritePixelsRoundToTwoPixelSteps() {
        assertEquals(40, spritePixels(40f))
        assertEquals(40, spritePixels(40.9f))
        assertEquals(42, spritePixels(41.1f))
        assertEquals(2, spritePixels(0.3f))
        assertTrue((1..400).all { spritePixels(it / 3f) % 2 == 0 })
    }

    @Test
    fun spriteKeysTellApartWhatTheyShould() {
        val base = spriteKey(5, 1, 3, false, 40)
        assertEquals(base, spriteKey(5, 1, 3, false, spritePixels(40.6f)))
        assertNotEquals(base, spriteKey(6, 1, 3, false, 40))
        assertNotEquals(base, spriteKey(5, 2, 3, false, 40))
        assertNotEquals(base, spriteKey(5, 1, 4, false, 40))
        assertNotEquals(base, spriteKey(5, 1, 3, true, 40))
        assertNotEquals(base, spriteKey(5, 1, 3, false, 42))
        val all = buildSet {
            for (id in 1..40) for (variant in 0..7) for (phase in 0 until PHASES) for (px in 2..100 step 2) add(spriteKey(id, variant, phase, false, px))
        }
        assertEquals(40 * 8 * PHASES * 50, all.size)
    }
}
