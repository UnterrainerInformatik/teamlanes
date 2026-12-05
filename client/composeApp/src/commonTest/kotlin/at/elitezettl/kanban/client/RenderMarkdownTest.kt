package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import at.elitezettl.kanban.client.board.renderClipped
import at.elitezettl.kanban.client.markdown.CODE_SCALE
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.markdown.MarkdownStyle
import at.elitezettl.kanban.client.markdown.PLACEHOLDER_TAG
import at.elitezettl.kanban.client.markdown.checkboxId
import at.elitezettl.kanban.client.markdown.renderMarkdown
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RenderMarkdownTest {

    private val link = Color(0xFF1F5FA8)
    private val muted = Color(0xFF79747E)
    private val codeBackground = Color(0x17000000)
    private val style = MarkdownStyle(link, muted, lightHighlightPalette, codeBackground = codeBackground)
    private val code = SpanStyle(fontFamily = FontFamily.Monospace, fontSize = CODE_SCALE.em, background = codeBackground)

    /** The visible text: placeholders removed. */
    private fun visible(text: AnnotatedString): String {
        val ranges = text.getStringAnnotations(PLACEHOLDER_TAG, 0, text.length)
        return text.text.filterIndexed { index, _ -> ranges.none { index >= it.start && index < it.end } }
    }

    private fun placeholderIds(text: AnnotatedString) =
        text.getStringAnnotations(PLACEHOLDER_TAG, 0, text.length).map { it.item }

    private fun styleAt(text: AnnotatedString, start: Int, end: Int) =
        text.spanStyles.filter { it.start <= start && it.end >= end }.map { it.item }

    @Test
    fun oneRenderedLinePerSourceLine() {
        val source = "Monitor\n\n- [x] **Tastatur**\n  - ==🔴Maus==\n> Zitat"
        val rendered = renderMarkdown(source, style).text
        assertEquals(listOf("Monitor", "", "Tastatur", "Maus", "> Zitat"), visible(rendered).split('\n'))
    }

    @Test
    fun noMarkersOrEmojiAreShown() {
        val source = "# **Dringend** Drucker\n==🟣Lizenz== und [Wiki](https://w.at) _heute_\n1. Holen"
        val text = visible(renderMarkdown(source, style).text)
        assertEquals("Dringend Drucker\nLizenz und Wiki heute\n1. Holen", text)
        HighlightColor.entries.forEach { assertTrue(it.emoji !in text) }
    }

    @Test
    fun stylesAtTheirRanges() {
        val rendered = renderMarkdown("**Dringend:** Drucker *heute* ==🔴App==", style).text
        val plain = rendered.text
        val bold = plain.indexOf("Dringend:")
        assertTrue(SpanStyle(fontWeight = FontWeight.Bold) in styleAt(rendered, bold, bold + 9))
        val italic = plain.indexOf("heute")
        assertTrue(SpanStyle(fontStyle = FontStyle.Italic) in styleAt(rendered, italic, italic + 5))
        val app = plain.indexOf("App")
        assertTrue(SpanStyle(background = lightHighlightPalette[HighlightColor.RED]) in styleAt(rendered, app, app + 3))
        assertTrue(styleAt(rendered, 0, plain.length).isEmpty())
    }

    @Test
    fun checkboxesAndBulletsArePlaceholders() {
        val rendered = renderMarkdown("Titel\n- [x] Holen\n- [ ] Aufsetzen\n  - Kabel", style)
        assertEquals(
            listOf(checkboxId(1, true), checkboxId(2, false), "indent", "bullet"),
            placeholderIds(rendered.text),
        )
        assertEquals(setOf(checkboxId(1, true), checkboxId(2, false), "indent", "bullet"), rendered.placeholders)
        val text = rendered.text
        val holen = text.text.indexOf("Holen")
        assertTrue(SpanStyle(color = muted) in styleAt(text, holen, holen + 5))
        val aufsetzen = text.text.indexOf("Aufsetzen")
        assertTrue(SpanStyle(color = muted) !in styleAt(text, aufsetzen, aufsetzen + 9))
    }

    @Test
    fun linksAreAnnotatedOnlyWhenInteractive() {
        val source = "[Wiki](https://wiki.example.com) https://a.at"
        val passive = renderMarkdown(source, style).text
        assertEquals(0, passive.getLinkAnnotations(0, passive.length).size)
        val underline = SpanStyle(color = link, textDecoration = TextDecoration.Underline)
        assertTrue(underline in styleAt(passive, 0, 4))
        val active = renderMarkdown(source, style.copy(interactiveLinks = true)).text
        val urls = active.getLinkAnnotations(0, active.length).map { (it.item as LinkAnnotation.Url).url }
        assertEquals(listOf("https://wiki.example.com", "https://a.at"), urls)
    }

    @Test
    fun headingsAreBoldAndCapped() {
        val rendered = renderMarkdown("# Hinweis\n## Ablauf", style.copy(maxHeadingScale = 1.1f)).text
        assertTrue(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.1.em) in styleAt(rendered, 0, 7))
        val ablauf = rendered.text.indexOf("Ablauf")
        assertTrue(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.1.em) in styleAt(rendered, ablauf, ablauf + 6))
        val uncapped = renderMarkdown("# Hinweis", style).text
        assertTrue(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.3.em) in styleAt(uncapped, 0, 7))
    }

    @Test
    fun titleModeDropsTheHeading() {
        val title = SpanStyle(fontWeight = FontWeight.SemiBold)
        val rendered = renderMarkdown("# **Dringend** Drucker tauschen", style, titleLine = 0, titleStyle = title).text
        assertEquals("Dringend Drucker tauschen", rendered.text)
        assertTrue(title in styleAt(rendered, 0, rendered.length))
        assertTrue(styleAt(rendered, 0, rendered.length).none { it.fontSize.isSpecified })
        assertTrue(SpanStyle(fontWeight = FontWeight.Bold) in styleAt(rendered, 0, 8))
    }

    @Test
    fun inlineCodeInTheCodeStyle() {
        val rendered = renderMarkdown("Befehl `ipconfig /all` ausführen", style).text
        assertEquals("Befehl ipconfig /all ausführen", rendered.text)
        val start = rendered.text.indexOf("ipconfig")
        assertTrue(code in styleAt(rendered, start, start + 13))
        assertTrue(code !in styleAt(rendered, 0, 6))
    }

    @Test
    fun codeBlockLinesAreShownAsWritten() {
        val source = "Drucker einrichten\n```bash\n  lpadmin -p HP -E\n- [ ] kein Punkt\n```"
        val rendered = renderMarkdown(source, style)
        val lines = visible(rendered.text).split('\n')
        assertEquals(listOf("Drucker einrichten", "", "  lpadmin -p HP -E", "- [ ] kein Punkt", ""), lines)
        assertTrue(rendered.placeholders.isEmpty())
        val text = rendered.text
        for (line in listOf("  lpadmin -p HP -E", "- [ ] kein Punkt")) {
            val start = text.text.indexOf(line)
            assertTrue(code in styleAt(text, start, start + line.length), line)
        }
    }

    @Test
    fun checkboxesAfterABlockKeepTheirSourceLine() {
        val rendered = renderMarkdown("Titel\n```\n- [ ] Beispiel\n```\n- [x] echt", style)
        assertEquals(listOf(checkboxId(4, true)), placeholderIds(rendered.text))
    }

    @Test
    fun fenceWithoutAClosingFenceIsText() {
        val rendered = renderMarkdown("Notiz\n```\n- [ ] Toner", style)
        assertEquals(listOf("Notiz", "```", "Toner"), visible(rendered.text).split('\n'))
        assertEquals(listOf(checkboxId(2, false)), placeholderIds(rendered.text))
    }

    @Test
    fun titleIsNeverAFence() {
        val rendered = renderMarkdown("\n```\nx\n```", style, titleLine = 1).text
        assertEquals("\n```\nx\n```", rendered.text)
        assertTrue(styleAt(rendered, 0, rendered.length).none { it.fontFamily != null })
    }

    @Test
    fun clippedBlockStaysCode() {
        val rendered = renderClipped("```\nping srv\nipconfig\nexit\n```", 3, style).text
        assertEquals(listOf("", "ping srv", "ipconfig…"), rendered.text.split('\n'))
        for (line in listOf("ping srv", "ipconfig…")) {
            val start = rendered.text.indexOf(line)
            assertTrue(code in styleAt(rendered, start, start + line.length), line)
        }
    }
}
