package at.elitezettl.kanban.client

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.markdown.applyHighlight
import at.elitezettl.kanban.client.markdown.continueList
import at.elitezettl.kanban.client.markdown.insertLink
import at.elitezettl.kanban.client.markdown.insertText
import at.elitezettl.kanban.client.markdown.toggleBullet
import at.elitezettl.kanban.client.markdown.toggleCheckbox
import at.elitezettl.kanban.client.markdown.toggleCheckboxItem
import at.elitezettl.kanban.client.markdown.wrapInline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MarkdownEditingTest {

    @Test
    fun colourASelectedWord() {
        val text = "Betrifft Applikation"
        val result = applyHighlight(TextFieldValue(text, TextRange(9, text.length)), HighlightColor.RED)
        assertEquals("Betrifft ==🔴Applikation==", result.text)
        assertEquals("Applikation", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun backwardSelectionIsWrappedToo() {
        val result = applyHighlight(TextFieldValue("ab cd", TextRange(5, 3)), HighlightColor.BLUE)
        assertEquals("ab ==🔵cd==", result.text)
    }

    @Test
    fun recolourAHighlight() {
        val text = "==🔴Applikation=="
        val result = applyHighlight(TextFieldValue(text, TextRange(8)), HighlightColor.GREEN)
        assertEquals("==🟢Applikation==", result.text)
        assertEquals(TextRange(8), result.selection)
    }

    @Test
    fun recolourAddsTheEmojiWhenMissing() {
        val result = applyHighlight(TextFieldValue("x ==Lizenz== y", TextRange(6)), HighlightColor.PURPLE)
        assertEquals("x ==🟣Lizenz== y", result.text)
        assertEquals(TextRange(8), result.selection)
    }

    @Test
    fun recolourGreyWithVariationSelector() {
        val result = applyHighlight(TextFieldValue("==⚫️a==", TextRange(5)), HighlightColor.RED)
        assertEquals("==🔴a==", result.text)
    }

    @Test
    fun recolourOnlyTheHighlightTheCursorIsIn() {
        val text = "==🔴a== b ==🔵c=="
        val result = applyHighlight(TextFieldValue(text, TextRange(text.indexOf('c'))), HighlightColor.GREEN)
        assertEquals("==🔴a== b ==🟢c==", result.text)
    }

    @Test
    fun insertAtTheCursor() {
        val inserted = applyHighlight(TextFieldValue("Betrifft ", TextRange(9)), HighlightColor.BLUE)
        assertEquals("Betrifft ==🔵==", inserted.text)
        // Typing goes between emoji and closing marker
        val cursor = inserted.selection.start
        assertEquals("Betrifft ==🔵Server==", inserted.text.substring(0, cursor) + "Server" + inserted.text.substring(cursor))
    }

    @Test
    fun cursorBetweenHighlightsInserts() {
        val result = applyHighlight(TextFieldValue("==a== x ==b==", TextRange(6)), HighlightColor.RED)
        assertEquals("==a== ==🔴==x ==b==", result.text)
    }

    @Test
    fun toggleCheckboxes() {
        val text = "Rechner Sabrina\n- [x] Abholen\n- [ ] **Neu** aufsetzen\n- [ ] bleibt"
        assertEquals("Rechner Sabrina\n- [x] Abholen\n- [x] **Neu** aufsetzen\n- [ ] bleibt", toggleCheckbox(text, 2))
        assertEquals("Rechner Sabrina\n- [ ] Abholen\n- [ ] **Neu** aufsetzen\n- [ ] bleibt", toggleCheckbox(text, 1))
        assertEquals("  * [x]", toggleCheckbox("  * [ ]", 0))
        assertEquals("- [ ] X", toggleCheckbox("- [X] X", 0))
        assertEquals(text, toggleCheckbox(text, 0))
        assertEquals(text, toggleCheckbox(text, 9))
    }

    private fun selected(value: TextFieldValue) = value.text.substring(value.selection.min, value.selection.max)

    private fun typed(value: TextFieldValue, input: String) =
        value.text.substring(0, value.selection.min) + input + value.text.substring(value.selection.max)

    @Test
    fun boldSelection() {
        val text = "Drucker heute tauschen"
        val result = wrapInline(TextFieldValue(text, TextRange(8, 13)), "**")
        assertEquals("Drucker **heute** tauschen", result.text)
        assertEquals("heute", selected(result))
    }

    @Test
    fun italicAtTheCursor() {
        val result = wrapInline(TextFieldValue("Preis ", TextRange(6)), "*")
        assertEquals("Preis **", result.text)
        assertEquals("Preis *ca. 300 €*", typed(result, "ca. 300 €"))
    }

    @Test
    fun boldAtTheCursor() {
        val result = wrapInline(TextFieldValue("a", TextRange(1)), "**")
        assertEquals("a****", result.text)
        assertEquals(TextRange(3), result.selection)
    }

    @Test
    fun bulletOnTheCursorLine() {
        val result = toggleBullet(TextFieldValue("Titel\nMonitor", TextRange(9)))
        assertEquals("Titel\n- Monitor", result.text)
        assertEquals(TextRange(11), result.selection)
    }

    @Test
    fun selectedLinesBecomeAListAndBack() {
        val text = "Titel\nMonitor\nTastatur"
        val listed = toggleBullet(TextFieldValue(text, TextRange(6, text.length)))
        assertEquals("Titel\n- Monitor\n- Tastatur", listed.text)
        assertEquals("Monitor\n- Tastatur", selected(listed))
        val back = toggleBullet(listed)
        assertEquals(text, back.text)
        assertEquals("Monitor\nTastatur", selected(back))
    }

    @Test
    fun bulletOnlyAddedWhereMissing() {
        val text = "- Monitor\nTastatur\n* Maus"
        assertEquals("- Monitor\n- Tastatur\n* Maus", toggleBullet(TextFieldValue(text, TextRange(0, text.length))).text)
    }

    @Test
    fun bulletOnACheckboxIsNotRemoved() {
        assertEquals("- [ ] Monitor", toggleBullet(TextFieldValue("- [ ] Monitor", TextRange(3))).text)
    }

    @Test
    fun bulletKeepsIndentation() {
        assertEquals("  - Maus", toggleBullet(TextFieldValue("  Maus", TextRange(4))).text)
        assertEquals("  Maus", toggleBullet(TextFieldValue("  - Maus", TextRange(6))).text)
    }

    @Test
    fun selectionEndingAtALineStartDoesNotTouchThatLine() {
        val text = "Monitor\nTastatur"
        assertEquals("- Monitor\nTastatur", toggleBullet(TextFieldValue(text, TextRange(0, 8))).text)
    }

    @Test
    fun bulletItemBecomesACheckbox() {
        val result = toggleCheckboxItem(TextFieldValue("  - Rechner holen", TextRange(10)))
        assertEquals("  - [ ] Rechner holen", result.text)
        assertEquals(TextRange(14), result.selection)
    }

    @Test
    fun checkboxOnSeveralLinesAndBack() {
        val text = "Monitor\n* Tastatur\n- [x] Maus"
        val boxed = toggleCheckboxItem(TextFieldValue(text, TextRange(0, text.length)))
        assertEquals("- [ ] Monitor\n- [ ] Tastatur\n- [x] Maus", boxed.text)
        val back = toggleCheckboxItem(boxed)
        assertEquals("Monitor\nTastatur\nMaus", back.text)
    }

    @Test
    fun checkboxOnAnEmptyLine() {
        val result = toggleCheckboxItem(TextFieldValue("Titel\n", TextRange(6)))
        assertEquals("Titel\n- [ ] ", result.text)
        assertEquals(TextRange(12), result.selection)
    }

    @Test
    fun removingACheckboxWithTheCursorInTheMarker() {
        val result = toggleCheckboxItem(TextFieldValue("- [X] Maus", TextRange(3)))
        assertEquals("Maus", result.text)
        assertEquals(TextRange(0), result.selection)
    }

    @Test
    fun linkAroundAWord() {
        val result = insertLink(TextFieldValue("Anleitung: Wiki", TextRange(11, 15)))
        assertEquals("Anleitung: [Wiki](https://)", result.text)
        assertEquals("https://", selected(result))
    }

    @Test
    fun linkAroundAnAddress() {
        val address = "https://wiki.example.com/drucker"
        val result = insertLink(TextFieldValue(address, TextRange(0, address.length)))
        assertEquals("[]($address)", result.text)
        assertEquals(TextRange(1), result.selection)
    }

    @Test
    fun linkAroundAMailAddress() {
        assertEquals("x [](mailto:a@b.at)", insertLink(TextFieldValue("x mailto:a@b.at", TextRange(2, 15))).text)
    }

    @Test
    fun linkAtTheCursor() {
        val result = insertLink(TextFieldValue("Siehe ", TextRange(6)))
        assertEquals("Siehe [](https://)", result.text)
        assertEquals(TextRange(7), result.selection)
    }

    @Test
    fun insertAnIconAtTheCursor() {
        val result = insertText(TextFieldValue("Rückruf an Anna", TextRange(0)), "📞")
        assertEquals("📞Rückruf an Anna", result.text)
        assertEquals(TextRange("📞".length), result.selection)
    }

    @Test
    fun iconReplacesTheSelection() {
        val result = insertText(TextFieldValue("Drucker OK", TextRange(10, 8)), "✅")
        assertEquals("Drucker ✅", result.text)
        assertEquals(TextRange(9), result.selection)
    }

    @Test
    fun compositeIconPutsTheCursorAfterAllItsCodePoints() {
        val icon = "👩‍💻"
        val result = insertText(TextFieldValue("Team  da", TextRange(5)), icon)
        assertEquals("Team 👩‍💻 da", result.text)
        assertEquals(TextRange(5 + icon.length), result.selection)
        assertEquals(" da", result.text.substring(result.selection.start))
    }

    /** The value after pressing Enter in [text] at the `|`, or with the selection between two `|`. */
    private fun enter(text: String): Pair<TextFieldValue, TextFieldValue> {
        val first = text.indexOf('|')
        val second = text.indexOf('|', first + 1)
        val plain = text.replace("|", "")
        val selection = if (second < 0) TextRange(first) else TextRange(first, second - 1)
        val previous = TextFieldValue(plain, selection)
        val next = TextFieldValue(
            plain.substring(0, selection.min) + "\n" + plain.substring(selection.max),
            TextRange(selection.min + 1),
        )
        return previous to next
    }

    /** [continueList] after Enter at the `|` of [text], shown with `|` at the resulting cursor; `null` when left alone. */
    private fun continued(text: String): String? {
        val (previous, next) = enter(text)
        val result = continueList(previous, next) ?: return null
        assertEquals(TextRange(result.selection.start), result.selection)
        return result.text.substring(0, result.selection.start) + "|" + result.text.substring(result.selection.start)
    }

    @Test
    fun bulletContinues() {
        assertEquals("Material\n- Monitor\n- |", continued("Material\n- Monitor|"))
    }

    @Test
    fun starAndPlusBulletsRepeatAsTheyAre() {
        assertEquals("T\n* a\n* |", continued("T\n* a|"))
        assertEquals("T\n+ a\n+ |", continued("T\n+ a|"))
    }

    @Test
    fun checkboxContinuesEmpty() {
        assertEquals("T\n- [x] Rechner holen\n- [ ] |", continued("T\n- [x] Rechner holen|"))
        assertEquals("T\n- [X] a\n- [ ] |", continued("T\n- [X] a|"))
        assertEquals("T\n* [ ] a\n- [ ] |", continued("T\n* [ ] a|"))
    }

    @Test
    fun numberedItemCountsUp() {
        assertEquals("T\n2. Neu aufsetzen\n3. |", continued("T\n2. Neu aufsetzen|"))
        assertEquals("T\n9. a\n10. |", continued("T\n9. a|"))
    }

    @Test
    fun indentationIsKept() {
        assertEquals("T\n  - Monitor\n  - |", continued("T\n  - Monitor|"))
        assertEquals("T\n\t1. a\n\t2. |", continued("T\n\t1. a|"))
    }

    @Test
    fun emptyItemEndsTheList() {
        assertEquals("T\n- [ ] Toner bestellen\n|", continued("T\n- [ ] Toner bestellen\n- [ ] |"))
        assertEquals("T\n- a\n|\nweiter", continued("T\n- a\n  -   |\nweiter"))
        assertEquals("T\n|", continued("T\n- [ ]|"))
    }

    @Test
    fun splitInTheMiddle() {
        assertEquals("T\n- Monitor \n- |Tastatur", continued("T\n- Monitor |Tastatur"))
    }

    @Test
    fun cursorInTheMarkerBreaksPlain() {
        assertNull(continued("T\n-| Monitor"))
        assertNull(continued("T\n |  - Monitor"))
        assertNull(continued("T\n- [|x] a"))
    }

    @Test
    fun plainLinesTitleAndCodeStayPlain() {
        assertNull(continued("T\nDrucker tauschen|"))
        assertNull(continued("- Titel|"))
        assertNull(continued("T\n```\n- [ ] kein Punkt|\n```"))
        assertNull(continued("T\n# Kopf|"))
    }

    @Test
    fun unclosedFenceDoesNotStopTheList() {
        assertEquals("T\n```\n- a\n- |", continued("T\n```\n- a|"))
    }

    @Test
    fun selectionReplacedByEnter() {
        assertEquals("T\n- Mon\n- |tatur", continued("T\n- Mon|itor Tas|tatur"))
    }

    @Test
    fun otherChangesAreLeftAlone() {
        val previous = TextFieldValue("T\n- a", TextRange(5))
        // Paste of text with a line break
        assertNull(continueList(previous, TextFieldValue("T\n- ab\nc", TextRange(9))))
        // A line break plus another change
        assertNull(continueList(previous, TextFieldValue("T\n- A\n", TextRange(6))))
        // A typed character
        assertNull(continueList(previous, TextFieldValue("T\n- ab", TextRange(6))))
    }
}
