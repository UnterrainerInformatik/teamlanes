package at.elitezettl.kanban.client

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import at.elitezettl.kanban.client.markdown.EmojiBlockTransformation
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.markdown.highlightEmojiAt
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EmojiBlockTransformationTest {

    private val transformation = EmojiBlockTransformation(lightHighlightPalette)

    @Test
    fun textWithoutEmojiIsUnchanged() {
        val result = transformation.filter(AnnotatedString("==Wichtig=="))
        assertEquals("==Wichtig==", result.text.text)
        assertSame(OffsetMapping.Identity, result.offsetMapping)
    }

    @Test
    fun everyEmojiBecomesOneColouredBlock() {
        for (color in HighlightColor.entries) {
            for (emoji in listOf(color.emoji, color.emoji + "️")) {
                for (text in listOf("$emoji==x", "==x$emoji", "a==${emoji}b==c")) {
                    val result = transformation.filter(AnnotatedString(text))
                    val shown = result.text
                    val block = shown.text.indexOf(' ')
                    assertEquals(text.length - emoji.length + 1, shown.length, text)
                    assertTrue(shown.spanStyles.any { it.start == block && it.item.background == lightHighlightPalette[color] })
                    roundTrip(text, result.offsetMapping, shown.length)
                }
            }
        }
    }

    @Test
    fun mappingAroundTwoBlocks() {
        val text = "==🟣Lizenz== ==⚫️x=="
        val result = transformation.filter(AnnotatedString(text))
        assertEquals("== Lizenz== == x==", result.text.text)
        val mapping = result.offsetMapping
        assertEquals(2, mapping.originalToTransformed(2))
        assertEquals(3, mapping.originalToTransformed(4))
        assertEquals(4, mapping.originalToTransformed(5))
        assertEquals(4, mapping.transformedToOriginal(3))
        val second = text.indexOf('⚫')
        assertEquals(second + 2, mapping.transformedToOriginal(mapping.originalToTransformed(second) + 1))
        roundTrip(text, mapping, result.text.length)
    }

    /** Every original offset outside an emoji maps there and back; every transformed offset maps to a valid one. */
    private fun roundTrip(text: String, mapping: OffsetMapping, shownLength: Int) {
        val inside = mutableSetOf<Int>()
        var i = 0
        while (i < text.length) {
            val emoji = highlightEmojiAt(text, i)
            if (emoji != null) {
                (i + 1 until i + emoji.second).forEach { inside += it }
                i += emoji.second
            } else {
                i++
            }
        }
        for (offset in 0..text.length) {
            val shown = mapping.originalToTransformed(offset)
            assertTrue(shown in 0..shownLength, "$text: $offset → $shown")
            if (offset !in inside) assertEquals(offset, mapping.transformedToOriginal(shown), "$text: $offset")
        }
        for (offset in 0..shownLength) {
            assertTrue(mapping.transformedToOriginal(offset) in 0..text.length)
        }
        assertEquals(text.length, mapping.transformedToOriginal(shownLength))
        assertEquals(shownLength, mapping.originalToTransformed(text.length))
    }
}
