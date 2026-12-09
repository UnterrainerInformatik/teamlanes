package at.elitezettl.kanban.client.markdown

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily

/**
 * The colour emoji font and the symbol font the web client loads in the background (`LoadIconFonts`), with the code
 * points the symbol font has ([symbolCoverage], sorted ranges; the two fonts share none).
 */
@Immutable
class IconFonts(val emoji: FontFamily, val symbols: FontFamily, val symbolCoverage: List<IntRange>)

/** The [IconFonts] once loaded, `null` before. See [withIconFonts] for why text needs them explicitly. */
val LocalIconFonts = compositionLocalOf<IconFonts?> { null }

/**
 * The runs of [text] that are emoji or symbols: code points in the emoji and symbol blocks (U+2300 to U+23FF, U+2600
 * to U+27BF, U+2B00 to U+2BFF, U+1F000 to U+1FAFF), any code point followed by a variation selector 16 (`U+FE0F`), and
 * the joiners, selectors, keycap marks and tags that build composite emoji. Ends are exclusive.
 */
fun emojiRanges(text: String): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var runStart = -1
    var i = 0
    while (i < text.length) {
        val codePoint = codePointAt(text, i)
        val next = i + charCount(codePoint)
        val emoji = isEmojiCodePoint(codePoint) || isComposing(codePoint) ||
            (next < text.length && text[next] == VARIATION_SELECTOR_16)
        if (emoji && runStart < 0) runStart = i
        if (!emoji && runStart >= 0) {
            ranges += runStart until i
            runStart = -1
        }
        i = next
    }
    if (runStart >= 0) ranges += runStart until text.length
    return ranges
}

/**
 * [text] with the icon fonts as spans on every [emojiRanges] run: the symbol font on the code points it has (➜, ★),
 * the emoji font on the rest; joiners, selectors, keycap marks and tags go with the code point before them. [text]
 * itself without [fonts] or without such a run.
 *
 * The font fallback alone does not do: the default font has some emoji as black symbols (`⚠`), so Skia never falls
 * back for them whatever the variation selector says; in the production build text laid out before the fonts were
 * registered keeps its boxes, and inside a span of the emoji font a missing glyph does not fall back to the symbol
 * font. Explicit spans change the text once the fonts are there, so it is laid out again, each glyph from its font.
 */
fun withIconFonts(text: AnnotatedString, fonts: IconFonts?): AnnotatedString {
    if (fonts == null) return text
    val ranges = emojiRanges(text.text)
    if (ranges.isEmpty()) return text
    val emoji = SpanStyle(fontFamily = fonts.emoji)
    val symbols = SpanStyle(fontFamily = fonts.symbols)
    return AnnotatedString.Builder(text).apply {
        ranges.forEach { range ->
            var start = range.first
            var style: SpanStyle? = null
            var i = range.first
            while (i <= range.last) {
                val codePoint = codePointAt(text.text, i)
                val own = when {
                    isComposing(codePoint) && style != null -> style
                    covers(fonts.symbolCoverage, codePoint) -> symbols
                    else -> emoji
                }
                if (own != style) {
                    style?.let { addStyle(it, start, i) }
                    start = i
                    style = own
                }
                i += charCount(codePoint)
            }
            style?.let { addStyle(it, start, range.last + 1) }
        }
    }.toAnnotatedString()
}

private fun isEmojiCodePoint(codePoint: Int): Boolean =
    codePoint in 0x2300..0x23FF ||
        codePoint in 0x2600..0x27BF ||
        codePoint in 0x2B00..0x2BFF ||
        codePoint in 0x1F000..0x1FAFF

/** Code points that only build a composite emoji with the one before. */
private fun isComposing(codePoint: Int): Boolean =
    codePoint == ZERO_WIDTH_JOINER ||
        codePoint == VARIATION_SELECTOR_16.code ||
        codePoint == KEYCAP ||
        codePoint in 0xE0020..0xE007F

private fun codePointAt(text: String, index: Int): Int {
    val high = text[index]
    if (high.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()) {
        return 0x10000 + ((high.code - 0xD800) shl 10) + (text[index + 1].code - 0xDC00)
    }
    return high.code
}

private fun charCount(codePoint: Int) = if (codePoint > 0xFFFF) 2 else 1

private const val VARIATION_SELECTOR_16 = '️'
private const val ZERO_WIDTH_JOINER = 0x200D
private const val KEYCAP = 0x20E3
