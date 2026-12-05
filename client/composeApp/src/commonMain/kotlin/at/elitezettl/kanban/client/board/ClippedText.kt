package at.elitezettl.kanban.client.board

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import at.elitezettl.kanban.client.markdown.PLACEHOLDER_TAG

/** The mark at the end of text that is cut off. */
const val ELLIPSIS = "…"

/**
 * The first [maxLines] lines of [text]. When non-blank lines follow, the last kept line loses its trailing blanks and
 * ends in `…`, so `Maus` and not `Maus …`. Text with at most [maxLines] lines comes back unchanged.
 */
fun clipLines(text: String, maxLines: Int): String {
    val lines = text.split('\n')
    if (lines.size <= maxLines || lines.drop(maxLines).all { it.isBlank() }) return text
    val kept = lines.take(maxLines)
    return (kept.dropLast(1) + (kept.last().trimEnd() + ELLIPSIS)).joinToString("\n")
}

/**
 * Text cut to [maxLines] that ends in `…` whenever anything is left out. Compose marks only a line that is too wide;
 * when wrapped lines push later text out of view, the text is cut at the end of the last visible line and laid out
 * again with the mark. The cut is kept per text and width, so the text is laid out again only when one of them changes.
 * Callers pass text already shortened with [clipLines], which covers the common case without a second layout.
 * [inlineContent] draws the placeholders of rendered Markdown; a cut never keeps a placeholder without the text after it.
 */
@Composable
fun ClippedText(
    text: AnnotatedString,
    maxLines: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    var cut by remember(text) { mutableStateOf<Cut?>(null) }
    val shown = cut?.let { withEllipsis(text, it.keep) } ?: text
    Text(
        shown,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
        inlineContent = inlineContent,
        onTextLayout = { layout ->
            val width = layout.layoutInput.constraints.maxWidth
            val current = cut
            if (current != null && current.width != width) {
                cut = null
                return@Text
            }
            val last = layout.lineCount - 1
            if (!layout.hasVisualOverflow || last < 0 || layout.isLineEllipsized(last)) return@Text
            val lineEnd = layout.getLineEnd(last, visibleEnd = true)
            // On the original text the last visible line's end is the cut; a cut text that still overflows (the mark
            // wrapped) gives up one more character, so each pass only shortens
            val keep = cutAt(text, if (current == null) lineEnd else minOf(current.keep - 1, lineEnd))
            if (keep > 0) cut = Cut(width, keep)
        },
    )
}

@Composable
fun ClippedText(
    text: String,
    maxLines: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) = ClippedText(AnnotatedString(text), maxLines, style, modifier, color)

/** [keep] characters of the original text are shown, followed by `…`, for a layout of [width] pixels. */
private data class Cut(val width: Int, val keep: Int)

/**
 * Length of the first [end] characters of [text] without trailing blanks, line breaks and placeholders: a cut inside
 * a placeholder moves to its start, and a bullet or checkbox without its text is dropped as well.
 */
internal fun cutAt(text: AnnotatedString, end: Int): Int {
    val placeholders = text.getStringAnnotations(PLACEHOLDER_TAG, 0, text.length)
    var length = end.coerceIn(0, text.length)
    while (true) {
        while (length > 0 && text[length - 1].isWhitespace()) length--
        val covering = placeholders.firstOrNull { it.start < length && it.end >= length } ?: return length
        length = covering.start
    }
}

/** The first [keep] characters of [text], annotations included, and `…` in the style of the last kept character. */
internal fun withEllipsis(text: AnnotatedString, keep: Int): AnnotatedString = buildAnnotatedString {
    append(text.subSequence(0, keep))
    val start = length
    append(ELLIPSIS)
    text.spanStyles.filter { it.start < keep && it.end >= keep }.forEach { addStyle(it.item, start, length) }
}
