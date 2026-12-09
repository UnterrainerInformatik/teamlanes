package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.markdown.covers
import at.elitezettl.kanban.client.markdown.fontCoverage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FontCoverageTest {

    @Test
    fun readsTheFormat12Groups() {
        val font = fontWithCmap(listOf(0x2605 to 0x2609, 0x260A to 0x260B, 0x1F650 to 0x1F67F))
        assertEquals(listOf(0x2605..0x260B, 0x1F650..0x1F67F), fontCoverage(font))
    }

    @Test
    fun noCmapNoCoverage() {
        assertTrue(fontCoverage(ByteArray(12)).isEmpty())
        assertTrue(fontCoverage(ByteArray(0)).isEmpty())
    }

    @Test
    fun coversFindsTheRange() {
        val ranges = listOf(0x2605..0x2609, 0x279C..0x279C, 0x1F650..0x1F67F)
        assertTrue(covers(ranges, 0x2605))
        assertTrue(covers(ranges, 0x279C))
        assertTrue(covers(ranges, 0x1F67F))
        assertFalse(covers(ranges, 0x26A0))
        assertFalse(covers(ranges, 0x41))
    }

    /** A font with only a table directory and a `cmap` holding one format 12 subtable with [groups]. */
    private fun fontWithCmap(groups: List<Pair<Int, Int>>): ByteArray {
        val bytes = mutableListOf<Byte>()
        fun u16(value: Int) { bytes += (value shr 8).toByte(); bytes += value.toByte() }
        fun u32(value: Int) { u16(value ushr 16); u16(value and 0xFFFF) }
        val cmapOffset = 12 + 16
        u32(0x00010000); u16(1); u16(0); u16(0); u16(0)
        "cmap".forEach { bytes += it.code.toByte() }
        u32(0); u32(cmapOffset); u32(0)
        u16(0); u16(1)
        u16(3); u16(10); u32(12)
        u16(12); u16(0); u32(16 + groups.size * 12); u32(0); u32(groups.size)
        groups.forEachIndexed { glyph, (start, end) -> u32(start); u32(end); u32(glyph + 1) }
        return bytes.toByteArray()
    }
}
