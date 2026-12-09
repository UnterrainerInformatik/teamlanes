package at.elitezettl.kanban.client.markdown

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * What picking a colour in the highlight menu does in the text field: with a selection it wraps it as `==` + emoji + selection + `==` and
 * keeps it selected; with the cursor inside a highlight it sets that highlight's colour emoji; otherwise it inserts
 * `==` + emoji + `==` and puts the cursor between emoji and closing `==`.
 */
fun applyHighlight(value: TextFieldValue, color: HighlightColor): TextFieldValue {
    val text = value.text
    val emoji = color.emoji
    val selection = value.selection
    if (!selection.collapsed) {
        val inner = text.substring(selection.min, selection.max)
        val start = selection.min + 2 + emoji.length
        return TextFieldValue(
            text.substring(0, selection.min) + "==" + emoji + inner + "==" + text.substring(selection.max),
            TextRange(start, start + inner.length),
        )
    }
    val cursor = selection.start
    val enclosing = enclosingHighlight(text, cursor)
    if (enclosing != null) {
        val contentStart = enclosing + 2
        val old = highlightEmojiAt(text, contentStart)?.second ?: 0
        val moved = if (cursor <= contentStart + old) contentStart + emoji.length else cursor + emoji.length - old
        return TextFieldValue(
            text.substring(0, contentStart) + emoji + text.substring(contentStart + old),
            TextRange(moved),
        )
    }
    return TextFieldValue(
        text.substring(0, cursor) + "==" + emoji + "==" + text.substring(cursor),
        TextRange(cursor + 2 + emoji.length),
    )
}

/**
 * Start of the opening `==` of the highlight [cursor] is in, or `null`. The `==` of the cursor's line are paired from
 * the left, like the renderer does; escaped ones do not count.
 */
private fun enclosingHighlight(text: String, cursor: Int): Int? {
    val lineStart = text.lastIndexOf('\n', cursor - 1) + 1
    val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
    val markers = mutableListOf<Int>()
    var i = lineStart
    while (i + 1 < lineEnd) {
        when {
            text[i] == '\\' -> i += 2
            text[i] == '=' && text[i + 1] == '=' -> { markers += i; i += 2 }
            else -> i++
        }
    }
    return markers.chunked(2).firstOrNull { it.size == 2 && cursor >= it[0] + 2 && cursor <= it[1] }?.get(0)
}

private val CHECKBOX_LINE = Regex("""^([ \t]*[-*+] \[)([ xX])(\](?: |$))""")

/** [text] with the checkbox on line [line] toggled (`[ ]` ↔ `[x]`); any other line is left as it is. */
fun toggleCheckbox(text: String, line: Int): String {
    val lines = text.split('\n').toMutableList()
    val source = lines.getOrNull(line) ?: return text
    val match = CHECKBOX_LINE.find(source) ?: return text
    val box = if (match.groupValues[2] == " ") "x" else " "
    lines[line] = match.groupValues[1] + box + match.groupValues[3] + source.substring(match.range.last + 1)
    return lines.joinToString("\n")
}

/**
 * What the bold (`**`) and italic (`*`) buttons do: with a selection it wraps it as [marker] + selection + [marker]
 * and keeps it selected; otherwise it inserts the marker twice and puts the cursor in the middle.
 */
fun wrapInline(value: TextFieldValue, marker: String): TextFieldValue {
    val text = value.text
    val selection = value.selection
    val start = selection.min + marker.length
    val inner = text.substring(selection.min, selection.max)
    return TextFieldValue(
        text.substring(0, selection.min) + marker + inner + marker + text.substring(selection.max),
        TextRange(start, start + inner.length),
    )
}

private val BULLET_ITEM = Regex("""^[-*+] """)
private val CHECKBOX_ITEM = Regex("""^[-*+] \[[ xX]] """)
private val DASH_CHECKBOX_ITEM = Regex("""^- \[[ xX]] """)

/**
 * What the bullet list button does on every line the cursor or selection touches, after its leading spaces: when
 * every line already is a `- ` item (not a checkbox), it removes `- `; otherwise it puts `- ` before each line that
 * is not yet a bullet item.
 */
fun toggleBullet(value: TextFieldValue): TextFieldValue {
    val bodies = touchedLines(value).map { it.body }
    val remove = bodies.all { it.startsWith("- ") && !DASH_CHECKBOX_ITEM.containsMatchIn(it) }
    return editLines(value) { body ->
        when {
            remove -> LineEdit(2, "")
            BULLET_ITEM.containsMatchIn(body) -> null
            else -> LineEdit(0, "- ")
        }
    }
}

/**
 * What the checkbox button does on every line the cursor or selection touches, after its leading spaces: when every
 * line already is a `- [ ] ` / `- [x] ` item, it removes that prefix; otherwise it turns each line into an empty
 * checkbox item, replacing an existing `- `, `* ` or `+ ` marker.
 */
fun toggleCheckboxItem(value: TextFieldValue): TextFieldValue {
    val bodies = touchedLines(value).map { it.body }
    val remove = bodies.all { DASH_CHECKBOX_ITEM.containsMatchIn(it) }
    return editLines(value) { body ->
        when {
            remove -> LineEdit(6, "")
            CHECKBOX_ITEM.containsMatchIn(body) -> null
            BULLET_ITEM.containsMatchIn(body) -> LineEdit(2, "- [ ] ")
            else -> LineEdit(0, "- [ ] ")
        }
    }
}

/**
 * Continues or ends a list when the text field went from [previous] to [next] by a single Enter: exactly one `\n`
 * replaced the old selection and the cursor sits right after it. On a list item line other than the first and outside
 * a fenced code block, with the cursor after the marker, an item with text gets the marker of the next item
 * ([ListMarker.next]) after the line break, so the text after the cursor moves into the new item; an item holding
 * nothing but its marker is cleared instead and no line break is added, which ends the list. Returns `null` for every
 * other change, which stays as it is.
 */
fun continueList(previous: TextFieldValue, next: TextFieldValue): TextFieldValue? {
    val old = previous.text
    val start = previous.selection.min
    val end = previous.selection.max
    val text = next.text
    if (next.selection != TextRange(start + 1) || text.length != old.length - (end - start) + 1) return null
    if (text[start] != '\n' || !text.startsWith(old.substring(0, start)) || !text.endsWith(old.substring(end))) return null

    // The text with the selection removed and without the line break; the line break goes in at start
    val base = old.substring(0, start) + old.substring(end)
    val lineStart = base.lastIndexOf('\n', start - 1) + 1
    if (lineStart == 0) return null
    val lineEnd = base.indexOf('\n', start).let { if (it < 0) base.length else it }
    val lineIndex = base.subSequence(0, lineStart).count { it == '\n' }
    if (lineIndex in codeBlockLines(base.split('\n'), firstLine = 1)) return null
    val line = base.substring(lineStart, lineEnd)
    val marker = listMarker(line) ?: return null
    if (start - lineStart < marker.end) return null
    if (line.substring(marker.end).isBlank()) {
        return TextFieldValue(base.substring(0, lineStart) + base.substring(lineEnd), TextRange(lineStart))
    }
    val inserted = "\n" + marker.next
    return TextFieldValue(
        base.substring(0, start) + inserted + base.substring(start),
        TextRange(start + inserted.length),
    )
}

/** What picking an icon does: [inserted] replaces the selection (or goes in at the cursor), the cursor after it. */
fun insertText(value: TextFieldValue, inserted: String): TextFieldValue {
    val text = value.text
    val selection = value.selection
    return TextFieldValue(
        text.substring(0, selection.min) + inserted + text.substring(selection.max),
        TextRange(selection.min + inserted.length),
    )
}

private val LINK_ADDRESS = Regex("""^(https://|http://|mailto:)""")

/**
 * What the link button does: a selected address becomes `[](address)` with the cursor between the brackets; other
 * selected text becomes `[text](https://)` with `https://` selected; otherwise it inserts `[](https://)` with the
 * cursor between the brackets.
 */
fun insertLink(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val selection = value.selection
    val before = text.substring(0, selection.min)
    val after = text.substring(selection.max)
    val inner = text.substring(selection.min, selection.max)
    return when {
        inner.isNotEmpty() && LINK_ADDRESS.containsMatchIn(inner) ->
            TextFieldValue("$before[]($inner)$after", TextRange(selection.min + 1))
        inner.isNotEmpty() -> {
            val address = selection.min + inner.length + 3
            TextFieldValue("$before[$inner](https://)$after", TextRange(address, address + "https://".length))
        }
        else -> TextFieldValue("$before[](https://)$after", TextRange(selection.min + 1))
    }
}

/** A line of the text: [bodyStart] is the offset after its leading spaces, [body] the rest of the line. */
private class Line(val bodyStart: Int, val body: String)

/** Replace the first [removed] characters of a line's body by [inserted]. */
private class LineEdit(val removed: Int, val inserted: String)

/** The lines the cursor or selection touches; a selection ending right at the start of a line does not touch it. */
private fun touchedLines(value: TextFieldValue): List<Line> {
    val text = value.text
    val selection = value.selection
    val last = if (!selection.collapsed && selection.max > 0 && text[selection.max - 1] == '\n') {
        selection.max - 1
    } else {
        selection.max
    }
    var lineStart = text.lastIndexOf('\n', selection.min - 1) + 1
    val lines = mutableListOf<Line>()
    while (true) {
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        var bodyStart = lineStart
        while (bodyStart < lineEnd && (text[bodyStart] == ' ' || text[bodyStart] == '\t')) bodyStart++
        lines += Line(bodyStart, text.substring(bodyStart, lineEnd))
        if (lineEnd >= last || lineEnd == text.length) return lines
        lineStart = lineEnd + 1
    }
}

/** Applies [edit] to the body of every touched line and moves the selection by the characters added or removed. */
private fun editLines(value: TextFieldValue, edit: (String) -> LineEdit?): TextFieldValue {
    val text = value.text
    val edits = touchedLines(value).mapNotNull { line -> edit(line.body)?.let { line.bodyStart to it } }
    val result = StringBuilder()
    var copied = 0
    for ((at, lineEdit) in edits) {
        result.append(text, copied, at).append(lineEdit.inserted)
        copied = at + lineEdit.removed
    }
    result.append(text, copied, text.length)

    fun move(offset: Int): Int {
        var shift = 0
        for ((at, lineEdit) in edits) {
            when {
                offset >= at + lineEdit.removed -> shift += lineEdit.inserted.length - lineEdit.removed
                offset >= at -> return at + shift + lineEdit.inserted.length
                else -> break
            }
        }
        return offset + shift
    }
    return TextFieldValue(result.toString(), TextRange(move(value.selection.start), move(value.selection.end)))
}
