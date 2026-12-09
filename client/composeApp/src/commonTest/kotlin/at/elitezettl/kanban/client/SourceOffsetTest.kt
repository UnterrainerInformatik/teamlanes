package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import at.elitezettl.kanban.client.markdown.MarkdownStyle
import at.elitezettl.kanban.client.markdown.renderMarkdown
import at.elitezettl.kanban.client.markdown.sourceOffset
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceOffsetTest {

    private val style = MarkdownStyle(Color.Blue, Color.Gray, lightHighlightPalette)

    /**
     * The source offset for a click in front of the [occurrence]th [target] in the rendered text of [source]; the
     * expected place is written as `|` in [expected], which is [source] with the cursor marked.
     */
    private fun assertCursor(expected: String, source: String, target: String, occurrence: Int = 1, titleLine: Int? = 0) {
        val rendered = renderMarkdown(source, style, titleLine).text.text
        var at = -1
        repeat(occurrence) { at = rendered.indexOf(target, at + 1) }
        check(at >= 0) { "'$target' not in '$rendered'" }
        val offset = sourceOffset(source, rendered, at, titleLine)
        assertEquals(expected, source.substring(0, offset) + "|" + source.substring(offset))
    }

    /** The source offset for the rendered offset [renderedOffset] (negative: from the end). */
    private fun cursorAt(source: String, renderedOffset: Int, titleLine: Int? = 0): String {
        val rendered = renderMarkdown(source, style, titleLine).text.text
        val at = if (renderedOffset < 0) rendered.length + renderedOffset + 1 else renderedOffset
        val offset = sourceOffset(source, rendered, at, titleLine)
        return source.substring(0, offset) + "|" + source.substring(offset)
    }

    @Test
    fun plainText() {
        assertCursor("Drucker |tauschen", "Drucker tauschen", "tauschen")
        assertCursor("Drucker\nim 2. |Stock", "Drucker\nim 2. Stock", "Stock")
    }

    @Test
    fun boldIsSkipped() {
        assertCursor("Drucker tauschen\n- [ ] **Toner** |bestellen", "Drucker tauschen\n- [ ] **Toner** bestellen", "bestellen")
        assertCursor("T\nein **To|ner**", "T\nein **Toner**", "ner")
        assertCursor("T\nein **|Toner**", "T\nein **Toner**", "Toner")
    }

    @Test
    fun italicIsSkipped() {
        assertCursor("T\nsehr *wich|tig* heute", "T\nsehr *wichtig* heute", "tig")
        assertCursor("T\nsehr _wichtig_ |heute", "T\nsehr _wichtig_ heute", "heute")
    }

    @Test
    fun highlightWithEmojiIsSkipped() {
        assertCursor("T\nbitte ==🔴|dringend== heute", "T\nbitte ==🔴dringend== heute", "dringend")
        assertCursor("T\nbitte ==🔴dringend== |heute", "T\nbitte ==🔴dringend== heute", "heute")
    }

    @Test
    fun links() {
        assertCursor("T\nsiehe [|Wiki](https://wiki.example.com) dazu", "T\nsiehe [Wiki](https://wiki.example.com) dazu", "Wiki")
        assertCursor("T\nsiehe [W|iki](https://wiki.example.com) dazu", "T\nsiehe [Wiki](https://wiki.example.com) dazu", "iki")
        assertCursor("T\nsiehe [Wiki](https://wiki.example.com) |dazu", "T\nsiehe [Wiki](https://wiki.example.com) dazu", "dazu")
        assertCursor("T\nsiehe https://wiki.|example.com dazu", "T\nsiehe https://wiki.example.com dazu", "example")
    }

    @Test
    fun escapeIsSkipped() {
        assertCursor("T\nPreis \\*|ca", "T\nPreis \\*ca", "ca")
    }

    @Test
    fun bulletAndCheckboxMapToTheItemText() {
        assertCursor("Drucker tauschen\n- |Kabel prüfen", "Drucker tauschen\n- Kabel prüfen", "·")
        assertCursor("Drucker tauschen\n- |Kabel prüfen", "Drucker tauschen\n- Kabel prüfen", "Kabel")
        assertCursor("T\n- [ ] |Toner", "T\n- [ ] Toner", "·")
        assertCursor("T\n- [x] To|ner", "T\n- [x] Toner", "ner")
    }

    @Test
    fun indentedItem() {
        assertCursor("T\n    - [ ] |Toner", "T\n    - [ ] Toner", "·", occurrence = 1)
        assertCursor("T\n    - [ ] |Toner", "T\n    - [ ] Toner", "·", occurrence = 3)
        assertCursor("T\n    - [ ] To|ner", "T\n    - [ ] Toner", "ner")
    }

    @Test
    fun numberedItem() {
        assertCursor("T\n2. |Stock", "T\n2. Stock", "2")
        assertCursor("T\n2. |Stock", "T\n2. Stock", ". ")
        assertCursor("T\n2. St|ock", "T\n2. Stock", "ock")
        assertCursor("T\n  12. |Stock", "T\n  12. Stock", "12")
    }

    @Test
    fun heading() {
        assertCursor("T\n## |Ablauf", "T\n## Ablauf", "Ablauf")
        assertCursor("T\n## Ab|lauf", "T\n## Ablauf", "lauf")
    }

    @Test
    fun titleLine() {
        assertCursor("# Drucker |tauschen\nx", "# Drucker tauschen\nx", "tauschen")
        assertCursor("\n**Drucker** |tauschen", "\n**Drucker** tauschen", "tauschen", titleLine = 1)
    }

    @Test
    fun codeBlockLinesMapColumnByColumn() {
        val source = "T\n```\n- **a** b\n```"
        assertCursor("T\n```\n- **a|** b\n```", source, "** b")
        assertEquals("T\n```\n|- **a** b\n```", cursorAt(source, 3))
    }

    @Test
    fun endOfLineIsTheEndOfTheSourceLine() {
        assertEquals("Drucker tauschen|\n2. Stock", cursorAt("Drucker tauschen\n2. Stock", "Drucker tauschen".length))
        assertEquals("T\nein **Toner**|", cursorAt("T\nein **Toner**", -1))
    }

    @Test
    fun emptyLine() {
        assertEquals("T\n|\nx", cursorAt("T\n\nx", 2))
        assertEquals("T\n- |", cursorAt("T\n- ", -1))
    }

    @Test
    fun startOfTextAndBeyond() {
        assertEquals("|Drucker", cursorAt("Drucker", 0))
        assertEquals("Drucker|", cursorAt("Drucker", 99))
    }
}
