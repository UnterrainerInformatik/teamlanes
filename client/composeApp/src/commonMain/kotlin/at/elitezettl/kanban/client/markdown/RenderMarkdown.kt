package at.elitezettl.kanban.client.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import at.elitezettl.kanban.client.season.LocalDecoration
import at.elitezettl.kanban.client.season.motif
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import at.elitezettl.kanban.client.resources.JetBrainsMonoNL_Regular
import at.elitezettl.kanban.client.resources.Res
import at.elitezettl.kanban.client.theme.HighlightPalette
import at.elitezettl.kanban.client.theme.LocalBoardColors
import at.elitezettl.kanban.client.theme.LocalHighlightPalette
import org.jetbrains.compose.resources.Font

/**
 * Colours and switches of the Markdown renderer. [maxHeadingScale] caps headings relative to the base text (on a
 * board card no heading is larger than the title). With [interactiveLinks] links carry a [LinkAnnotation.Url] and open
 * on click; without, they only look like links, so a click goes to whatever holds the text. Inline code and code blocks
 * are drawn in [codeFont] on [codeBackground], at [CODE_SCALE] of the surrounding text. Emoji and symbols are drawn in
 * the [iconFonts] once they are loaded (see [withIconFonts]).
 */
@Immutable
data class MarkdownStyle(
    val link: Color,
    val muted: Color,
    val highlights: HighlightPalette,
    val maxHeadingScale: Float = HEADING_SCALES.first(),
    val interactiveLinks: Boolean = false,
    val codeFont: FontFamily = FontFamily.Monospace,
    val codeBackground: Color = Color.Unspecified,
    val iconFonts: IconFonts? = null,
)

/** Size of code relative to the surrounding text, so the monospace font's larger x-height does not stand out. */
const val CODE_SCALE = 0.9f

/** Size of `#`, `##` and `###` to `######` headings, relative to the base text. */
val HEADING_SCALES = listOf(1.3f, 1.15f, 1.05f)

/** String annotation on every placeholder (bullet, checkbox, indent), with the placeholder id as item. */
const val PLACEHOLDER_TAG = "markdown:placeholder"

private const val BULLET = "bullet"
private const val INDENT = "indent"
private const val CHECKBOX = "checkbox"

/** The id of the checkbox placeholder on source line [line]. */
fun checkboxId(line: Int, done: Boolean) = "$CHECKBOX:${if (done) "done" else "open"}:$line"

/** Rendered text and the ids of the placeholders it uses, for [markdownInlineContent]. */
@Immutable
data class RenderedMarkdown(val text: AnnotatedString, val placeholders: Set<String>)

/**
 * Renders [text] line by line as described in `web-markdown`: every source line becomes one line. The line with index
 * [titleLine] is rendered in title mode (heading markers dropped, no heading size) with [titleStyle] on top. The lines
 * in [codeLines] belong to code blocks: a fence shows no text, every other such line is shown as written in the code
 * style. By default they are found in [text] itself, from the line after the title on; a caller that renders a cut
 * text passes the lines found in the whole text, so a block whose closing fence was cut off stays a block.
 */
fun renderMarkdown(
    text: String,
    style: MarkdownStyle,
    titleLine: Int? = null,
    titleStyle: SpanStyle? = null,
    codeLines: Set<Int>? = null,
): RenderedMarkdown {
    val placeholders = mutableSetOf<String>()
    val lines = text.split('\n')
    val code = codeLines ?: codeBlockLines(lines, firstLine = (titleLine ?: -1) + 1)
    val rendered = buildAnnotatedString {
        lines.forEachIndexed { index, source ->
            if (index > 0) append('\n')
            if (index in code) {
                if (!isCodeFence(source)) appendSpan(Span(source, code = true), style, muted = null)
                return@forEachIndexed
            }
            val line = parseMarkdownLine(source)
            val title = index == titleLine
            fun placeholder(id: String) {
                placeholders += id
                pushStringAnnotation(PLACEHOLDER_TAG, id)
                appendInlineContent(id, PLACEHOLDER_TEXT)
                pop()
            }
            val lineStart = length
            repeat(line.indent) { placeholder(INDENT) }
            when (val block = line.block) {
                Block.Bullet -> placeholder(BULLET)
                is Block.Checkbox -> placeholder(checkboxId(index, block.done))
                is Block.Numbered -> append("${block.number} ")
                is Block.Heading, Block.Plain -> Unit
            }
            val block = line.block
            val lineStyle = when {
                title -> titleStyle
                block is Block.Heading -> SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = minOf(HEADING_SCALES[minOf(block.level, HEADING_SCALES.size) - 1], style.maxHeadingScale).em,
                )
                else -> null
            }
            val muted = if (block is Block.Checkbox && block.done) SpanStyle(color = style.muted) else null
            line.spans.forEach { span -> appendSpan(span, style, muted) }
            lineStyle?.let { addStyle(it, lineStart, length) }
        }
    }
    return RenderedMarkdown(withIconFonts(rendered, style.iconFonts), placeholders)
}

/** The hidden text behind a placeholder; Latin-1, so no font fallback is ever needed. */
private const val PLACEHOLDER_TEXT = "·"

private fun AnnotatedString.Builder.appendSpan(span: Span, style: MarkdownStyle, muted: SpanStyle?) {
    val start = length
    val link = span.link
    if (link != null && style.interactiveLinks) {
        withLink(LinkAnnotation.Url(link, TextLinkStyles(linkStyle(style)))) { append(span.text) }
    } else {
        append(span.text)
        if (link != null) addStyle(linkStyle(style), start, length)
    }
    val end = length
    muted?.let { addStyle(it, start, end) }
    if (span.code) addStyle(codeStyle(style), start, end)
    if (span.bold) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
    if (span.italic) addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
    span.highlight?.let { addStyle(SpanStyle(background = style.highlights[it]), start, end) }
}

private fun codeStyle(style: MarkdownStyle) =
    SpanStyle(fontFamily = style.codeFont, fontSize = CODE_SCALE.em, background = style.codeBackground)

private fun linkStyle(style: MarkdownStyle) = SpanStyle(color = style.link, textDecoration = TextDecoration.Underline)

/**
 * [MarkdownStyle] from the current theme. The code font is bundled with the client (JetBrains Mono without
 * ligatures, so code shows exactly the characters it holds); until it is loaded Compose draws the default font.
 */
@Composable
fun markdownStyle(maxHeadingScale: Float = HEADING_SCALES.first(), interactiveLinks: Boolean = false): MarkdownStyle {
    val font = Font(Res.font.JetBrainsMonoNL_Regular)
    val codeFont = remember(font) { FontFamily(font) }
    return MarkdownStyle(
        link = MaterialTheme.colorScheme.primary,
        muted = MaterialTheme.colorScheme.outline,
        highlights = LocalHighlightPalette.current,
        maxHeadingScale = maxHeadingScale,
        interactiveLinks = interactiveLinks,
        codeFont = codeFont,
        codeBackground = LocalBoardColors.current.codeBackground,
        iconFonts = LocalIconFonts.current,
    )
}

/** [renderMarkdown], kept per text and style (the theme is part of the style). */
@Composable
fun rememberMarkdown(
    text: String,
    style: MarkdownStyle,
    titleLine: Int? = null,
    titleStyle: SpanStyle? = null,
    codeLines: Set<Int>? = null,
): RenderedMarkdown = remember(text, style, titleLine, titleStyle, codeLines) {
    renderMarkdown(text, style, titleLine, titleStyle, codeLines)
}

/**
 * Drawn shapes for the [placeholders] of a [RenderedMarkdown], sized in `em` so they follow the text size. With
 * [onToggle] a checkbox reacts to clicks and passes its source line; without, clicks go to whatever holds the text.
 * With [seasonal] (the card dialog) bullets take the current season's shape.
 */
@Composable
fun markdownInlineContent(
    placeholders: Set<String>,
    onToggle: ((Int) -> Unit)? = null,
    seasonal: Boolean = false,
): Map<String, InlineTextContent> {
    val scene = if (seasonal) LocalDecoration.current?.scene else null
    val colors = MaterialTheme.colorScheme
    val mark = colors.onSurfaceVariant
    val primary = colors.primary
    val onPrimary = colors.onPrimary
    return remember(placeholders, onToggle, mark, primary, onPrimary, scene) {
        placeholders.associateWith { id ->
            when {
                id == BULLET -> InlineTextContent(Placeholder(1.2.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                    Canvas(Modifier.fillMaxSize()) {
                        if (scene != null) {
                            // The season's bullet, drawn still in the text's own size
                            motif(size.height * 0.45f, size.height / 2, size.height * 0.85f) { with(scene) { bullet() } }
                        } else {
                            drawCircle(mark, radius = size.height * 0.16f, center = Offset(size.height * 0.45f, size.height / 2))
                        }
                    }
                }
                id == INDENT -> InlineTextContent(Placeholder(1.4.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {}
                else -> {
                    val parts = id.split(':')
                    val done = parts[1] == "done"
                    val line = parts[2].toInt()
                    InlineTextContent(Placeholder(1.4.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                        val click = onToggle?.let { toggle ->
                            Modifier.clickable(role = Role.Checkbox) { toggle(line) }
                        } ?: Modifier
                        Box(Modifier.fillMaxSize().then(click)) {
                            Canvas(Modifier.fillMaxSize()) { drawCheckbox(done, mark, primary, onPrimary) }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCheckbox(
    done: Boolean,
    mark: Color,
    fill: Color,
    check: Color,
) {
    val side = size.height * 0.82f
    val topLeft = Offset((size.height - side) / 2, (size.height - side) / 2)
    val corner = CornerRadius(side * 0.18f)
    val stroke = side * 0.12f
    if (!done) {
        drawRoundRect(
            mark,
            topLeft = topLeft + Offset(stroke / 2, stroke / 2),
            size = Size(side - stroke, side - stroke),
            cornerRadius = corner,
            style = Stroke(stroke),
        )
        return
    }
    drawRoundRect(fill, topLeft = topLeft, size = Size(side, side), cornerRadius = corner)
    // A tick like Icons.Check, drawn into the box
    val path = Path().apply {
        moveTo(topLeft.x + side * 0.22f, topLeft.y + side * 0.52f)
        lineTo(topLeft.x + side * 0.42f, topLeft.y + side * 0.72f)
        lineTo(topLeft.x + side * 0.78f, topLeft.y + side * 0.32f)
    }
    drawPath(path, check, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
