package at.elitezettl.kanban.client.cards

import androidx.compose.ui.text.input.TextFieldValue

/** Pause after which typing starts a new undo step; matches the autosave pause. */
const val TYPING_STEP_PAUSE_MS = 1_000L

/** Undo steps kept beyond the initial text; older ones are dropped. */
const val MAX_HISTORY_STEPS = 100

/**
 * The undo history of the card text in the card dialog: snapshots of the text with cursor and selection, starting
 * with [initial]. A value with the same text as the current snapshot only updates its cursor and selection, so cursor
 * moves are never steps. Typing within [TYPING_STEP_PAUSE_MS] of the previous typing merges into one step, unless an
 * undo or redo came in between; every other change is a step of its own. A change after an undo drops what could have
 * been redone. Pure, with the clock passed in, so it can be tested without waiting.
 */
class TextHistory(initial: TextFieldValue) {
    private val entries = mutableListOf(initial)
    private var index = 0
    private var lastTypingAt: Long? = null

    val canUndo: Boolean get() = index > 0
    val canRedo: Boolean get() = index < entries.lastIndex

    /** Records [value] after a change: [typing] for the text field and typed characters, false for buttons and ticks. */
    fun record(value: TextFieldValue, typing: Boolean, nowMillis: Long) {
        if (value.text == entries[index].text) {
            entries[index] = value
            return
        }
        val previousTypingAt = lastTypingAt
        lastTypingAt = if (typing) nowMillis else null
        if (typing && previousTypingAt != null && index > 0 && nowMillis - previousTypingAt < TYPING_STEP_PAUSE_MS) {
            entries[index] = value
            return
        }
        while (entries.lastIndex > index) entries.removeAt(entries.lastIndex)
        entries.add(value)
        index++
        if (entries.size > MAX_HISTORY_STEPS + 1) {
            entries.removeAt(0)
            index--
        }
    }

    /** The value before the last step, or `null` when there is nothing to undo. */
    fun undo(): TextFieldValue? {
        if (!canUndo) return null
        lastTypingAt = null
        index--
        return entries[index]
    }

    /** The value after the last undone step, or `null` when there is nothing to redo. */
    fun redo(): TextFieldValue? {
        if (!canRedo) return null
        lastTypingAt = null
        index++
        return entries[index]
    }
}
