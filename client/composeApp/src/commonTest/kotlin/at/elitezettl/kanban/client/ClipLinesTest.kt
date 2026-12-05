package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import at.elitezettl.kanban.client.board.clipLines
import at.elitezettl.kanban.client.board.cutAt
import at.elitezettl.kanban.client.board.withEllipsis
import at.elitezettl.kanban.client.markdown.MarkdownStyle
import at.elitezettl.kanban.client.markdown.PLACEHOLDER_TAG
import at.elitezettl.kanban.client.markdown.renderMarkdown
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClipLinesTest {

    @Test
    fun moreLinesThanFitEndInTheMark() {
        assertEquals("Monitor\nTastatur\nMaus…", clipLines("Monitor\nTastatur\nMaus\nDockingstation\nHeadset", 3))
    }

    @Test
    fun trailingBlanksGoBeforeTheMark() {
        assertEquals("Monitor\nTastatur\nMaus…", clipLines("Monitor\nTastatur\nMaus  \nHeadset", 3))
    }

    @Test
    fun textThatFitsStaysUnchanged() {
        assertEquals("Monitor\nTastatur\nMaus", clipLines("Monitor\nTastatur\nMaus", 3))
        assertEquals("Monitor", clipLines("Monitor", 3))
        assertEquals("", clipLines("", 3))
    }

    @Test
    fun blankLinesInBetweenCount() {
        assertEquals("Monitor\n\nMaus…", clipLines("Monitor\n\nMaus\nHeadset", 3))
        assertEquals("Monitor\n…", clipLines("Monitor\n\nMaus", 2))
    }

    @Test
    fun onlyBlankLinesAfterwardsLeaveNothingOut() {
        assertEquals("Monitor\n \n", clipLines("Monitor\n \n", 1))
    }

    @Test
    fun compactCardKeepsOneLine() {
        assertEquals("Neu aufsetzen…", clipLines("Neu aufsetzen\nAn Luki übergeben", 1))
    }

    private val style = MarkdownStyle(Color.Blue, Color.Gray, lightHighlightPalette)

    @Test
    fun cutBeforeACheckboxDropsTheBox() {
        val text = renderMarkdown("Rechner holen\n- [ ] Neu aufsetzen", style).text
        val box = text.text.indexOf('\n') + 1
        // A cut right after the box keeps neither the box nor the line break
        assertEquals(box - 1, cutAt(text, box + 1))
        // A cut inside the item keeps the box
        assertEquals(box + 4, cutAt(text, box + 4))
    }

    @Test
    fun cutAfterIndentAndBulletDropsBoth() {
        val text = renderMarkdown("Arbeitsplatz\n  - Monitor", style).text
        assertEquals("Arbeitsplatz".length, cutAt(text, text.text.indexOf("Monitor")))
    }

    @Test
    fun stylesAndPlaceholdersAreKeptUpToTheCut() {
        val text = renderMarkdown("- [x] **Rechner holen** und aufsetzen", style).text
        val keep = cutAt(text, text.text.indexOf("holen") + 3)
        val shown = withEllipsis(text, keep)
        assertTrue(shown.text.endsWith("Rechner hol…"))
        assertEquals(1, shown.getStringAnnotations(PLACEHOLDER_TAG, 0, shown.length).size)
        val bold = shown.spanStyles.filter { it.item == SpanStyle(fontWeight = FontWeight.Bold) }
        // The bold run up to the cut, and the mark in the style of the last kept character
        assertEquals(listOf(shown.text.indexOf("Rechner") to keep, keep to keep + 1), bold.map { it.start to it.end })
    }
}
