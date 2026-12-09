package at.elitezettl.kanban.client.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import at.elitezettl.kanban.client.theme.HighlightPalette

/**
 * Shows each colour emoji of the text field as a small block in its highlight colour, as in a highlight it stands for
 * the colour. The block is one character, so the cursor moves over it in one step; the text itself keeps the emoji.
 * Other emoji and symbols get the [iconFonts] once they are loaded (see [withIconFonts]).
 */
class EmojiBlockTransformation(
    private val palette: HighlightPalette,
    private val iconFonts: IconFonts? = null,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        // Start offsets of each emoji in the original and in the transformed text, and its original length
        val blocks = mutableListOf<Block>()
        val shown = buildAnnotatedString {
            var i = 0
            var copiedUntil = 0
            while (i < source.length) {
                val emoji = highlightEmojiAt(source, i)
                if (emoji == null) {
                    i++
                    continue
                }
                append(text.subSequence(copiedUntil, i))
                blocks += Block(original = i, length = emoji.second, transformed = length)
                withStyle(SpanStyle(background = palette[emoji.first], letterSpacing = 0.3.em)) { append(BLOCK) }
                i += emoji.second
                copiedUntil = i
            }
            append(text.subSequence(copiedUntil, source.length))
        }
        if (blocks.isEmpty()) return TransformedText(withIconFonts(text, iconFonts), OffsetMapping.Identity)
        return TransformedText(withIconFonts(shown, iconFonts), BlockMapping(blocks))
    }

    override fun equals(other: Any?) =
        other is EmojiBlockTransformation && other.palette == palette && other.iconFonts == iconFonts

    override fun hashCode() = 31 * palette.hashCode() + iconFonts.hashCode()

    private class Block(val original: Int, val length: Int, val transformed: Int)

    private class BlockMapping(private val blocks: List<Block>) : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            var shift = 0
            for (block in blocks) {
                if (offset <= block.original) break
                // Inside an emoji the cursor sits after the block
                if (offset < block.original + block.length) return block.transformed + 1
                shift += block.length - 1
            }
            return offset - shift
        }

        override fun transformedToOriginal(offset: Int): Int {
            var shift = 0
            for (block in blocks) {
                if (offset <= block.transformed) break
                shift += block.length - 1
            }
            return offset + shift
        }
    }

    private companion object {
        /** A non-breaking space, so the block never wraps away from its text. */
        const val BLOCK = " "
    }
}
