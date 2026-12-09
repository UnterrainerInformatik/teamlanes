package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.markdown.Block
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.markdown.MarkdownLine
import at.elitezettl.kanban.client.markdown.Span
import at.elitezettl.kanban.client.markdown.codeBlockLines
import at.elitezettl.kanban.client.markdown.contentStart
import at.elitezettl.kanban.client.markdown.highlightEmojiAt
import at.elitezettl.kanban.client.markdown.parseMarkdownLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MarkdownLineTest {

    private fun plain(vararg spans: Span) = MarkdownLine(Block.Plain, 0, spans.toList())
    private fun text(t: String) = Span(t)

    /** Lines that are shown exactly as written. */
    @Test
    fun literalLines() {
        for (line in listOf(
            "Preis *ca. 300 €",
            "> Zitat",
            "| a | b |",
            "Ordner alt_neu_2026 löschen",
            "#Hashtag",
            "[klick](javascript:alert(1))",
            "[Wiki](wiki.example.com)",
            "a ** b ** c",
            "====",
            "==offen",
            "1.5 Liter",
            "-Minus",
            "Taste ` drücken",
            "leeres `` Paar",
            "",
        )) {
            val parsed = parseMarkdownLine(line)
            assertEquals(Block.Plain, parsed.block, line)
            assertEquals(line, parsed.plainText, line)
            assertEquals(parsed.spans.size, parsed.spans.count { it == Span(it.text) }, line)
        }
    }

    @Test
    fun escapedMarkers() {
        assertEquals(plain(text("Datei *.pdf schicken")), parseMarkdownLine("Datei \\*.pdf schicken"))
        assertEquals(plain(text("# kein Titel")), parseMarkdownLine("\\# kein Titel"))
        assertEquals(plain(text("==nicht== \\")), parseMarkdownLine("\\==nicht\\== \\\\"))
        assertEquals(plain(text("_a_ [b]")), parseMarkdownLine("\\_a\\_ \\[b]"))
        assertEquals(plain(text("`kein` Code")), parseMarkdownLine("\\`kein\\` Code"))
    }

    @Test
    fun boldAndItalic() {
        assertEquals(
            plain(Span("Dringend:", bold = true), text(" Drucker "), Span("heute", italic = true), text(" tauschen")),
            parseMarkdownLine("**Dringend:** Drucker *heute* tauschen"),
        )
        assertEquals(
            plain(Span("a", bold = true), text(" "), Span("b", italic = true), text(" "), Span("c", bold = true, italic = true)),
            parseMarkdownLine("__a__ _b_ ***c***"),
        )
    }

    @Test
    fun nestedEmphasis() {
        assertEquals(
            plain(Span("a ", bold = true), Span("b", bold = true, italic = true), Span(" c", bold = true)),
            parseMarkdownLine("**a *b* c**"),
        )
        assertEquals(
            plain(Span("Neu", bold = true, highlight = HighlightColor.GREEN), Span(" da", highlight = HighlightColor.GREEN)),
            parseMarkdownLine("==🟢**Neu** da=="),
        )
    }

    @Test
    fun highlights() {
        assertEquals(
            plain(
                text("Betrifft "),
                Span("Applikation", highlight = HighlightColor.RED),
                text(" und "),
                Span("Netzwerk", highlight = HighlightColor.GREEN),
            ),
            parseMarkdownLine("Betrifft ==🔴Applikation== und ==🟢Netzwerk=="),
        )
        assertEquals(
            plain(Span("Wichtig", highlight = HighlightColor.YELLOW), text(" bis Freitag")),
            parseMarkdownLine("==Wichtig== bis Freitag"),
        )
        // Any other character after `==` belongs to the text
        assertEquals(plain(Span("❤ x", highlight = HighlightColor.YELLOW)), parseMarkdownLine("==❤ x=="))
        // An empty highlight with a colour (inserted from the highlight menu) shows nothing
        assertEquals(plain(text("a "), text(" b")), parseMarkdownLine("a ==🔵== b"))
    }

    @Test
    fun everyColourEmoji() {
        for (color in HighlightColor.entries) {
            assertEquals(plain(Span("x", highlight = color)), parseMarkdownLine("==${color.emoji}x=="), color.name)
        }
        assertEquals(plain(Span("x", highlight = HighlightColor.GREY)), parseMarkdownLine("==⚫️x=="))
        assertEquals(HighlightColor.GREY to 2, highlightEmojiAt("⚫️", 0))
        assertEquals(HighlightColor.PURPLE to 2, highlightEmojiAt("🟣", 0))
        assertNull(highlightEmojiAt("x", 0))
    }

    @Test
    fun bulletLists() {
        assertEquals(MarkdownLine(Block.Bullet, 0, listOf(text("Monitor"))), parseMarkdownLine("- Monitor"))
        assertEquals(MarkdownLine(Block.Bullet, 0, listOf(text("Maus"))), parseMarkdownLine("+ Maus"))
        // `*` as list marker versus italic
        assertEquals(
            MarkdownLine(Block.Bullet, 0, listOf(Span("heute", italic = true))),
            parseMarkdownLine("* *heute*"),
        )
        assertEquals(plain(Span("heute", italic = true), text(" tauschen")), parseMarkdownLine("*heute* tauschen"))
    }

    @Test
    fun nestedItems() {
        assertEquals(1, parseMarkdownLine("  - Monitor").indent)
        assertEquals(1, parseMarkdownLine("\t- Monitor").indent)
        assertEquals(2, parseMarkdownLine("    1. Kabel").indent)
        assertEquals(3, parseMarkdownLine("            - tief").indent)
        assertEquals(Block.Bullet, parseMarkdownLine("   - Monitor").block)
    }

    @Test
    fun numberedItems() {
        assertEquals(MarkdownLine(Block.Numbered("1."), 0, listOf(text("Rechner holen"))), parseMarkdownLine("1. Rechner holen"))
        assertEquals(Block.Numbered("12."), parseMarkdownLine("12. Zwölf").block)
    }

    @Test
    fun checkboxes() {
        assertEquals(MarkdownLine(Block.Checkbox(true), 0, listOf(text("Rechner holen"))), parseMarkdownLine("- [x] Rechner holen"))
        assertEquals(Block.Checkbox(true), parseMarkdownLine("- [X] Groß").block)
        assertEquals(MarkdownLine(Block.Checkbox(false), 0, listOf(text("An Luki übergeben"))), parseMarkdownLine("- [ ] An Luki übergeben"))
        assertEquals(MarkdownLine(Block.Checkbox(false), 0, emptyList()), parseMarkdownLine("- [ ]"))
        assertEquals(MarkdownLine(Block.Checkbox(false), 1, listOf(Span("Neu", bold = true), text(" aufsetzen"))), parseMarkdownLine("  - [ ] **Neu** aufsetzen"))
        // Without the space after the box it is a bullet
        assertEquals(MarkdownLine(Block.Bullet, 0, listOf(text("[ ]x"))), parseMarkdownLine("- [ ]x"))
    }

    @Test
    fun headings() {
        assertEquals(MarkdownLine(Block.Heading(2), 0, listOf(text("Ablauf"))), parseMarkdownLine("## Ablauf"))
        assertEquals(Block.Heading(6), parseMarkdownLine("###### Klein").block)
        assertEquals(Block.Plain, parseMarkdownLine("####### Zu viele").block)
        assertEquals(
            MarkdownLine(Block.Heading(1), 0, listOf(Span("Dringend", bold = true), text(" Drucker tauschen"))),
            parseMarkdownLine("# **Dringend** Drucker tauschen"),
        )
    }

    @Test
    fun namedLinks() {
        assertEquals(
            plain(text("Anleitung: "), Span("Wiki", link = "https://wiki.example.com/drucker")),
            parseMarkdownLine("Anleitung: [Wiki](https://wiki.example.com/drucker)"),
        )
        assertEquals(plain(Span("Mail", link = "mailto:it@example.com")), parseMarkdownLine("[Mail](mailto:it@example.com)"))
        // Parentheses and underscores inside the address
        assertEquals(
            plain(Span("Seite", link = "https://de.wikipedia.org/wiki/Drucker_(Gerät)")),
            parseMarkdownLine("[Seite](https://de.wikipedia.org/wiki/Drucker_(Gerät))"),
        )
        assertEquals(
            plain(Span("a", italic = true), text(" "), Span("b_c", link = "https://x.at/b_c_d"), text(" "), Span("e", italic = true)),
            parseMarkdownLine("_a_ [b_c](https://x.at/b_c_d) _e_"),
        )
        assertEquals(plain(Span("fett", bold = true, link = "https://x.at")), parseMarkdownLine("[**fett**](https://x.at)"))
    }

    @Test
    fun bareAddresses() {
        assertEquals(
            plain(text("Siehe "), Span("https://example.com/ticket/42", link = "https://example.com/ticket/42")),
            parseMarkdownLine("Siehe https://example.com/ticket/42"),
        )
        // Trailing punctuation and an unbalanced parenthesis stay outside
        assertEquals(
            plain(text("("), Span("http://a.at/x_y", link = "http://a.at/x_y"), text(").")),
            parseMarkdownLine("(http://a.at/x_y)."),
        )
        // The clip mark after a cut line is not part of the address
        assertEquals(
            plain(Span("https://a.at", link = "https://a.at"), text("…")),
            parseMarkdownLine("https://a.at…"),
        )
        // Underscores in a bare address do not start italics
        assertEquals(
            plain(text("_x "), Span("https://a.at/a_b", link = "https://a.at/a_b"), text(" z")),
            parseMarkdownLine("_x https://a.at/a_b z"),
        )
        assertEquals(plain(text("xhttps://a.at")), parseMarkdownLine("xhttps://a.at"))
    }

    @Test
    fun clipMarkAfterClosingMarkers() {
        assertEquals(plain(Span("Maus", bold = true), text("…")), parseMarkdownLine("**Maus**…"))
    }

    @Test
    fun inlineCode() {
        assertEquals(
            plain(text("Befehl "), Span("ipconfig /all", code = true), text(" ausführen")),
            parseMarkdownLine("Befehl `ipconfig /all` ausführen"),
        )
    }

    @Test
    fun nothingInterpretedInsideInlineCode() {
        assertEquals(
            plain(text("Pfad "), Span("C:\\temp\\*_alt_*", code = true), text(" löschen")),
            parseMarkdownLine("Pfad `C:\\temp\\*_alt_*` löschen"),
        )
        assertEquals(plain(Span("**a** http://x [b](https://y) ==c==", code = true)), parseMarkdownLine("`**a** http://x [b](https://y) ==c==`"))
    }

    @Test
    fun codeInsideOtherMarkup() {
        // The emphasis closer inside the code does not count
        assertEquals(
            plain(Span("a ", italic = true), Span("b*", italic = true, code = true), Span(" c", italic = true)),
            parseMarkdownLine("*a `b*` c*"),
        )
        assertEquals(
            plain(Span("x", bold = true, code = true)),
            parseMarkdownLine("**`x`**"),
        )
        assertEquals(
            plain(Span("a==b", highlight = HighlightColor.DEFAULT, code = true)),
            parseMarkdownLine("==`a==b`=="),
        )
    }

    @Test
    fun codeBlock() {
        val lines = listOf("Drucker einrichten", "```bash", "  lpadmin -p HP -E", "- [ ] kein Punkt", "```")
        assertEquals(setOf(1, 2, 3, 4), codeBlockLines(lines, firstLine = 1))
    }

    @Test
    fun fenceWithoutAClosingFence() {
        assertEquals(emptySet(), codeBlockLines(listOf("Notiz", "```", "- [ ] Toner"), firstLine = 1))
        // Pairs top-down: the third fence has no partner
        assertEquals(setOf(0, 1, 2), codeBlockLines(listOf("```", "a", "``` ", "b", "```c++")))
    }

    @Test
    fun titleIsNeverAFence() {
        assertEquals(setOf(1, 2, 3), codeBlockLines(listOf("```", "```", "x", "```"), firstLine = 1))
        assertEquals(emptySet(), codeBlockLines(listOf("Titel", "``` bash", "x", "```"), firstLine = 1))
    }

    @Test
    fun contentStartSkipsTheBlockMarker() {
        assertEquals(0, contentStart("Drucker tauschen"))
        assertEquals(0, contentStart("#Hashtag"))
        assertEquals(0, contentStart("1.5 Liter"))
        assertEquals(0, contentStart("-Minus"))
        assertEquals(2, contentStart("# Titel"))
        assertEquals(4, contentStart("### Titel"))
        assertEquals(2, contentStart("- Kabel"))
        assertEquals(6, contentStart("- [ ] Toner"))
        assertEquals(6, contentStart("* [x] Toner"))
        assertEquals(5, contentStart("- [ ]"))
        assertEquals(4, contentStart("  - Kabel"))
        assertEquals(3, contentStart("2. Stock"))
        assertEquals(5, contentStart("\t10. Stock"))
    }
}
