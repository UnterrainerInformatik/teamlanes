package at.elitezettl.kanban.client

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import at.elitezettl.kanban.client.cards.MAX_HISTORY_STEPS
import at.elitezettl.kanban.client.cards.TextHistory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextHistoryTest {

    private fun value(text: String, cursor: Int = text.length) = TextFieldValue(text, TextRange(cursor))

    /** Types [suffix] onto [start] one character at a time, [stepMillis] apart, starting at [atMillis]. */
    private fun TextHistory.type(start: String, suffix: String, atMillis: Long, stepMillis: Long = 100): String {
        var text = start
        suffix.forEachIndexed { i, char ->
            text += char
            record(value(text), typing = true, nowMillis = atMillis + i * stepMillis)
        }
        return text
    }

    @Test
    fun nothingToUndoOnStart() {
        val history = TextHistory(value("Drucker tauschen"))
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo())
        assertNull(history.redo())
    }

    @Test
    fun typingRunIsOneStep() {
        val history = TextHistory(value("Drucker tauschen"))
        history.type("Drucker tauschen", " im 2. Stock", atMillis = 0)
        assertEquals(value("Drucker tauschen"), history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun pauseSplitsTyping() {
        val history = TextHistory(value(""))
        val first = history.type("", "abc", atMillis = 0)
        history.type(first, "def", atMillis = 5_000)
        assertEquals("abc", history.undo()?.text)
        assertEquals("", history.undo()?.text)
    }

    @Test
    fun buttonStepIsAlwaysSeparate() {
        val history = TextHistory(value(""))
        history.type("", "ab", atMillis = 0)
        history.record(value("ab**"), typing = false, nowMillis = 250)
        history.record(value("ab**c"), typing = true, nowMillis = 300)
        assertEquals("ab**", history.undo()?.text)
        assertEquals("ab", history.undo()?.text)
        assertEquals("", history.undo()?.text)
    }

    @Test
    fun undoRestoresSelection() {
        val history = TextHistory(value("Drucker heute tauschen"))
        // Selecting `heute` is no step, but the selection is kept for the undo
        history.record(TextFieldValue("Drucker heute tauschen", TextRange(8, 13)), typing = true, nowMillis = 0)
        assertFalse(history.canUndo)
        history.record(TextFieldValue("Drucker **heute** tauschen", TextRange(10, 15)), typing = false, nowMillis = 100)
        assertEquals(TextFieldValue("Drucker heute tauschen", TextRange(8, 13)), history.undo())
    }

    @Test
    fun redoAfterUndo() {
        val history = TextHistory(value(""))
        history.type("", "Toner", atMillis = 0)
        assertEquals("", history.undo()?.text)
        assertTrue(history.canRedo)
        assertEquals(value("Toner"), history.redo())
        assertFalse(history.canRedo)
        assertEquals("", history.undo()?.text)
        assertEquals("Toner", history.redo()?.text)
    }

    @Test
    fun typingAfterUndoIsANewStep() {
        val history = TextHistory(value(""))
        history.type("", "abc", atMillis = 0)
        history.undo()
        history.redo()
        // Within the pause, but after an undo and redo: a step of its own
        history.record(value("abcd"), typing = true, nowMillis = 400)
        assertEquals("abc", history.undo()?.text)
    }

    @Test
    fun newRecordDropsRedo() {
        val history = TextHistory(value(""))
        history.type("", "abc", atMillis = 0)
        history.undo()
        history.record(value("x"), typing = true, nowMillis = 2_000)
        assertFalse(history.canRedo)
        assertNull(history.redo())
        assertEquals("", history.undo()?.text)
    }

    @Test
    fun cursorMoveIsNoStep() {
        val history = TextHistory(value("abc"))
        history.record(value("abc", cursor = 1), typing = true, nowMillis = 0)
        history.record(value("abc", cursor = 2), typing = false, nowMillis = 5_000)
        assertFalse(history.canUndo)
    }

    @Test
    fun keepsAtMostTheLimit() {
        val history = TextHistory(value(""))
        repeat(MAX_HISTORY_STEPS + 20) { history.record(value("$it"), typing = false, nowMillis = it * 10_000L) }
        var undone = 0
        var oldest: TextFieldValue? = null
        while (true) {
            oldest = history.undo() ?: break
            undone++
        }
        assertEquals(MAX_HISTORY_STEPS, undone)
        // The 20 oldest values are gone
        assertEquals("19", oldest?.text)
    }
}
