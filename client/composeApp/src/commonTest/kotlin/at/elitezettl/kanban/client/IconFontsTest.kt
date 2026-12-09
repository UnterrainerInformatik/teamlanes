package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import at.elitezettl.kanban.client.markdown.IconFonts
import at.elitezettl.kanban.client.markdown.MarkdownStyle
import at.elitezettl.kanban.client.markdown.emojiRanges
import at.elitezettl.kanban.client.markdown.renderMarkdown
import at.elitezettl.kanban.client.markdown.withIconFonts
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class IconFontsTest {

    // ➜ U+279C and ★ U+2605 are in the symbol font, as in the bundled subset of Noto Sans Symbols 2
    private val fonts = IconFonts(FontFamily.Cursive, FontFamily.Serif, listOf(0x2605..0x2609, 0x2798..0x27A0))

    @Test
    fun selectorTakesTheCodePointBeforeIt() {
        assertEquals(listOf(0 until 2), emojiRanges("⚠️ Toner leer"))
        assertEquals(listOf(5 until 7), emojiRanges("Info ℹ️"))
    }

    @Test
    fun surrogatePairAndKeycap() {
        assertEquals(listOf(2 until 5, 6 until 9), emojiRanges("a 🖥️ 1️⃣"))
    }

    @Test
    fun compositeEmojiIsOneRun() {
        val text = "Team 👩‍💻 und 👍🏽"
        assertEquals(listOf("👩‍💻", "👍🏽"), emojiRanges(text).map { text.substring(it.first, it.last + 1) })
    }

    @Test
    fun symbolsAreRunsToo() {
        val text = "Server ➜ Halle 2 ★ ✅"
        assertEquals(listOf("➜", "★", "✅"), emojiRanges(text).map { text.substring(it.first, it.last + 1) })
    }

    @Test
    fun textCharactersAreNoRun() {
        assertTrue(emojiRanges("Drucker – „Halle“ … 300 € → OK; Ünd № 5").isEmpty())
    }

    @Test
    fun withoutFontsTheTextStaysTheSame() {
        val text = AnnotatedString("⚠️ Toner")
        assertSame(text, withIconFonts(text, null))
    }

    @Test
    fun eachCodePointGetsItsFont() {
        val text = "x ⚠️★✅ ➜"
        val spans = withIconFonts(AnnotatedString(text), fonts).spanStyles
            .map { text.substring(it.start, it.end) to it.item.fontFamily }
        assertEquals(
            listOf("⚠️" to FontFamily.Cursive, "★" to FontFamily.Serif, "✅" to FontFamily.Cursive, "➜" to FontFamily.Serif),
            spans,
        )
    }

    @Test
    fun selectorStaysWithTheSymbolFont() {
        val spans = withIconFonts(AnnotatedString("★️"), fonts).spanStyles
        assertEquals(1, spans.size)
        assertEquals(FontFamily.Serif, spans.single().item.fontFamily)
        assertEquals(2, spans.single().end)
    }

    @Test
    fun renderedMarkdownUsesTheIconFontsAlsoInCode() {
        val style = MarkdownStyle(Color.Blue, Color.Gray, lightHighlightPalette, iconFonts = fonts)
        val rendered = renderMarkdown("Titel\n`⚠️ heiß` und ⚠️", style, titleLine = 0).text
        val emojiSpans = rendered.spanStyles.filter { it.item.fontFamily == FontFamily.Cursive }
        assertEquals(2, emojiSpans.size)
        emojiSpans.forEach { assertEquals("⚠️", rendered.text.substring(it.start, it.end)) }
    }
}
