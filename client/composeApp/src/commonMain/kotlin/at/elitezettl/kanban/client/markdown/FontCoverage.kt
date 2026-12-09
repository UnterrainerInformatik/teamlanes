package at.elitezettl.kanban.client.markdown

/**
 * The code points a TrueType/OpenType font has glyphs for, read from its `cmap` table (the first format 12 subtable,
 * which covers the whole Unicode range), as sorted, non-overlapping ranges. Empty when the font has no such subtable
 * or the data is broken.
 */
fun fontCoverage(font: ByteArray): List<IntRange> = try {
    val cmap = tableOffset(font, "cmap")
    if (cmap < 0) {
        emptyList()
    } else {
        val subtables = u16(font, cmap + 2)
        val format12 = (0 until subtables)
            .map { cmap + u32(font, cmap + 4 + it * 8 + 4).toInt() }
            .firstOrNull { u16(font, it) == 12 }
        if (format12 == null) emptyList() else format12Groups(font, format12)
    }
} catch (_: IndexOutOfBoundsException) {
    emptyList()
}

/** Whether [codePoint] lies in one of the sorted [ranges]. */
fun covers(ranges: List<IntRange>, codePoint: Int): Boolean {
    var low = 0
    var high = ranges.size - 1
    while (low <= high) {
        val middle = (low + high) ushr 1
        val range = ranges[middle]
        when {
            codePoint < range.first -> high = middle - 1
            codePoint > range.last -> low = middle + 1
            else -> return true
        }
    }
    return false
}

/** The offset of the table [tag] in the font's table directory, or -1. */
private fun tableOffset(font: ByteArray, tag: String): Int {
    val tables = u16(font, 4)
    for (i in 0 until tables) {
        val record = 12 + i * 16
        val name = (0 until 4).map { font[record + it].toInt().toChar() }.joinToString("")
        if (name == tag) return u32(font, record + 8).toInt()
    }
    return -1
}

/** The groups of a format 12 subtable: start and end code point of each, merged where they touch. */
private fun format12Groups(font: ByteArray, subtable: Int): List<IntRange> {
    val groups = u32(font, subtable + 12).toInt()
    val ranges = mutableListOf<IntRange>()
    for (i in 0 until groups) {
        val group = subtable + 16 + i * 12
        val start = u32(font, group).toInt()
        val end = u32(font, group + 4).toInt()
        val last = ranges.lastOrNull()
        if (last != null && start <= last.last + 1) {
            ranges[ranges.size - 1] = last.first..maxOf(last.last, end)
        } else {
            ranges += start..end
        }
    }
    return ranges
}

private fun u16(data: ByteArray, at: Int): Int = ((data[at].toInt() and 0xFF) shl 8) or (data[at + 1].toInt() and 0xFF)

private fun u32(data: ByteArray, at: Int): Long = (u16(data, at).toLong() shl 16) or u16(data, at + 2).toLong()
