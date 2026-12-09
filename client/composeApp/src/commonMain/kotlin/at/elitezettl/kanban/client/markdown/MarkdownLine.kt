package at.elitezettl.kanban.client.markdown

/**
 * The 8 highlight colours of `==…==`, chosen by a circle emoji right after the opening `==` (Obsidian style). The
 * order is the order of the colours in the card dialog's highlight menu.
 */
enum class HighlightColor(val emoji: String) {
    RED("🔴"),
    ORANGE("🟠"),
    YELLOW("🟡"),
    GREEN("🟢"),
    BLUE("🔵"),
    PURPLE("🟣"),
    BROWN("🟤"),
    GREY("⚫"),
    ;

    companion object {
        /** The colour of a highlight without an emoji. */
        val DEFAULT = YELLOW
    }
}

/** Variation selector 16, which may follow `⚫` (and is consumed with it). */
const val EMOJI_PRESENTATION = '️'

/** The colour emoji starting at [index] of [text] and its length (with a trailing U+FE0F), or `null`. */
fun highlightEmojiAt(text: CharSequence, index: Int): Pair<HighlightColor, Int>? {
    for (color in HighlightColor.entries) {
        val emoji = color.emoji
        if (index + emoji.length > text.length) continue
        if (emoji.indices.all { text[index + it] == emoji[it] }) {
            val end = index + emoji.length
            val length = if (end < text.length && text[end] == EMOJI_PRESENTATION) emoji.length + 1 else emoji.length
            return color to length
        }
    }
    return null
}

/** How a line is drawn as a whole. */
sealed interface Block {
    data object Plain : Block
    data class Heading(val level: Int) : Block
    data object Bullet : Block
    /** A numbered item; [number] is shown as written, `1.` for example. */
    data class Numbered(val number: String) : Block
    data class Checkbox(val done: Boolean) : Block
}

/** A run of text with one style; [link] is the address when the run is a link, [code] marks inline code. */
data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val highlight: HighlightColor? = null,
    val link: String? = null,
    val code: Boolean = false,
)

/** One parsed line: its [block] kind, the list [indent] level (0 to 3) and its inline [spans]. */
data class MarkdownLine(val block: Block, val indent: Int, val spans: List<Span>) {
    /** The text as it is shown, without markers. */
    val plainText: String get() = spans.joinToString("") { it.text }
}

/** Highest list indentation level; deeper items are drawn at this level. */
const val MAX_INDENT = 3

/**
 * A bullet item, optionally with a checkbox. The server counts the checkbox items with the same rule
 * (`CHECKLIST_ITEM` in `CardRules.java`, checkbox required there); when one of them changes, change the other too.
 */
private val LIST_ITEM = Regex("""^([ \t]*)([-*+]) (?:\[([ xX])\](?: |$))?""")
private val NUMBERED_ITEM = Regex("""^([ \t]*)(\d{1,9}\.) """)
private val HEADING = Regex("""^(#{1,6}) """)

/**
 * Parses one line of a card text. Only the subset of `web-markdown` is understood: headings, bullet, numbered and
 * checkbox items, bold, italic, highlights, links and inline code. Everything else, and every marker that is not closed
 * on the line, stays as written. Lines of a code block are not parsed here (see [codeBlockLines]).
 */
fun parseMarkdownLine(line: String): MarkdownLine {
    HEADING.find(line)?.let { match ->
        return MarkdownLine(Block.Heading(match.groupValues[1].length), 0, parseInline(line.substring(match.range.last + 1)))
    }
    LIST_ITEM.find(line)?.let { match ->
        val box = match.groups[3]?.value
        val block = if (box == null) Block.Bullet else Block.Checkbox(done = box != " ")
        return MarkdownLine(block, indentLevel(match.groupValues[1]), parseInline(line.substring(match.range.last + 1)))
    }
    NUMBERED_ITEM.find(line)?.let { match ->
        val block = Block.Numbered(match.groupValues[2])
        return MarkdownLine(block, indentLevel(match.groupValues[1]), parseInline(line.substring(match.range.last + 1)))
    }
    return MarkdownLine(Block.Plain, 0, parseInline(line))
}

/**
 * The offset in [line] where its inline text starts, after the heading, list (with checkbox) or numbered marker that
 * [parseMarkdownLine] drops; 0 for a plain line.
 */
fun contentStart(line: String): Int {
    val match = HEADING.find(line) ?: LIST_ITEM.find(line) ?: NUMBERED_ITEM.find(line) ?: return 0
    return match.range.last + 1
}

/**
 * The marker of a list item line: [end] is the offset after the leading blanks and the marker (with its checkbox), and
 * [next] the leading blanks and marker that continue the list on the following line: a bullet repeats as it is, a number
 * counts up and a checkbox continues as an empty `- [ ] `.
 */
class ListMarker(val end: Int, val next: String)

/** The list marker of [line] as [parseMarkdownLine] reads it (bullet, checkbox or numbered item), or `null`. */
fun listMarker(line: String): ListMarker? {
    LIST_ITEM.find(line)?.let { match ->
        val indent = match.groupValues[1]
        val next = if (match.groups[3] == null) indent + match.groupValues[2] + " " else "$indent- [ ] "
        return ListMarker(match.range.last + 1, next)
    }
    NUMBERED_ITEM.find(line)?.let { match ->
        val number = match.groupValues[2].dropLast(1).toLong() + 1
        return ListMarker(match.range.last + 1, "${match.groupValues[1]}$number. ")
    }
    return null
}

/**
 * A code fence: three backticks, optionally a language word, trailing blanks. The server skips checklist items inside
 * code blocks with the same rule (`CODE_FENCE` in `CardRules.java`); when one of them changes, change the other too.
 */
private val CODE_FENCE = Regex("""^```[A-Za-z0-9_+#.-]*[ \t]*$""")

/** Whether [line] is a code fence (it opens or closes a block only when paired, see [codeBlockLines]). */
fun isCodeFence(line: String): Boolean = CODE_FENCE.matches(line)

/**
 * Indices of the lines of closed code blocks in [lines]: both fences and everything between them. Fences pair top-down
 * from [firstLine] on (lines before it, such as the title, are never fences); a last fence without a partner opens no
 * block.
 */
fun codeBlockLines(lines: List<String>, firstLine: Int = 0): Set<Int> {
    val block = mutableSetOf<Int>()
    var open: Int? = null
    for (index in firstLine.coerceAtLeast(0) until lines.size) {
        if (!isCodeFence(lines[index])) continue
        val start = open
        if (start == null) {
            open = index
        } else {
            block += start..index
            open = null
        }
    }
    return block
}

/** One level per two spaces or one tab, at most [MAX_INDENT]. */
private fun indentLevel(leading: String): Int {
    val tabs = leading.count { it == '\t' }
    val spaces = leading.length - tabs
    return (tabs + spaces / 2).coerceAtMost(MAX_INDENT)
}

/** Characters a backslash makes literal. */
private const val ESCAPABLE = "\\*_=[]()#-+.!`"

private val SAFE_SCHEMES = listOf("https://", "http://", "mailto:")
private val BARE_SCHEMES = listOf("https://", "http://")

/** Inline spans of [text], unstyled at the top level. */
fun parseInline(text: String): List<Span> = InlineParser(text).parse(0, text.length, Span(""))

private class InlineParser(private val s: String) {

    /** Spans of `s[start, end)`, each styled like [style] plus its own markup. */
    fun parse(start: Int, end: Int, style: Span): List<Span> {
        val out = mutableListOf<Span>()
        val buffer = StringBuilder()
        fun flush() {
            if (buffer.isNotEmpty()) out += style.copy(text = buffer.toString())
            buffer.clear()
        }
        var i = start
        while (i < end) {
            val c = s[i]
            if (c == '\\' && i + 1 < end && s[i + 1] in ESCAPABLE) {
                buffer.append(s[i + 1])
                i += 2
                continue
            }
            val codeClose = codeCloseAt(i, end)
            if (codeClose != null) {
                flush()
                out += style.copy(text = s.substring(i + 1, codeClose), code = true)
                i = codeClose + 1
                continue
            }
            if (c == '`' && i + 1 < end && s[i + 1] == '`') {
                // An empty pair stays as written
                buffer.append("``")
                i += 2
                continue
            }
            val link = linkAt(i, end)
            if (link != null) {
                flush()
                val linked = style.copy(link = link.address)
                out += if (link.labelStart == null) {
                    listOf(linked.copy(text = s.substring(i, link.end)))
                } else {
                    parse(link.labelStart, link.labelEnd, linked)
                }
                i = link.end
                continue
            }
            if (c == '=' && i + 1 < end && s[i + 1] == '=') {
                val close = findHighlightClose(i + 2, end)
                if (close != null) {
                    flush()
                    val emoji = highlightEmojiAt(s, i + 2)
                    val contentStart = i + 2 + (emoji?.second ?: 0)
                    out += parse(contentStart, close, style.copy(highlight = emoji?.first ?: HighlightColor.DEFAULT))
                    i = close + 2
                    continue
                }
                buffer.append("==")
                i += 2
                continue
            }
            if (c == '*' || c == '_') {
                val run = runLength(i, end, c)
                val emphasis = emphasisAt(i, run, end, c)
                if (emphasis != null) {
                    flush()
                    val (size, close) = emphasis
                    val styled = style.copy(bold = style.bold || size >= 2, italic = style.italic || size != 2)
                    out += parse(i + size, close, styled)
                    i = close + size
                    continue
                }
                buffer.append(s, i, i + run)
                i += run
                continue
            }
            buffer.append(c)
            i++
        }
        flush()
        return out
    }

    /**
     * The closing backtick of inline code opened at [i], with at least one character between them, or `null`. The
     * content is taken verbatim, so the closer is the next backtick, escaped or not.
     */
    private fun codeCloseAt(i: Int, end: Int): Int? {
        if (s[i] != '`') return null
        val close = s.indexOf('`', i + 1)
        return if (close > i + 1 && close < end) close else null
    }

    private class Link(val end: Int, val address: String, val labelStart: Int?, val labelEnd: Int)

    /** A named link `[label](address)` with a safe scheme or a bare `http(s)://` address at [i]. */
    private fun linkAt(i: Int, end: Int): Link? {
        val c = s[i]
        if (c == '[') {
            val labelEnd = findUnescaped(']', i + 1, end) ?: return null
            if (labelEnd == i + 1 || labelEnd + 1 >= end || s[labelEnd + 1] != '(') return null
            val addressStart = labelEnd + 2
            var depth = 0
            var j = addressStart
            while (j < end) {
                when (s[j]) {
                    '(' -> depth++
                    ')' -> if (depth == 0) break else depth--
                }
                if (s[j].isWhitespace()) return null
                j++
            }
            if (j >= end) return null
            val address = s.substring(addressStart, j)
            if (SAFE_SCHEMES.none { address.startsWith(it, ignoreCase = true) && address.length > it.length }) return null
            return Link(j + 1, address, i + 1, labelEnd)
        }
        if (c != 'h' && c != 'H') return null
        if (i > 0 && !s[i - 1].isWhitespace() && s[i - 1] != '(') return null
        val scheme = BARE_SCHEMES.firstOrNull { s.startsWith(it, i, ignoreCase = true) } ?: return null
        var j = i + scheme.length
        while (j < end && !s[j].isWhitespace() && s[j] != '…' && s[j] != '<' && s[j] != '>' && s[j] != '"') j++
        // Trailing punctuation and a closing parenthesis without its opener belong to the sentence
        while (j > i + scheme.length) {
            val last = s[j - 1]
            val unbalanced = last == ')' && s.substring(i, j).count { it == '(' } < s.substring(i, j).count { it == ')' }
            if (last in ".,;:!?*_" || unbalanced) j-- else break
        }
        if (j == i + scheme.length) return null
        val address = s.substring(i, j)
        return Link(j, address, null, j)
    }

    /** The start of the closing `==` of a highlight opened before [from], with something in between. */
    private fun findHighlightClose(from: Int, end: Int): Int? {
        var j = from
        while (j + 1 < end) {
            if (s[j] == '\\') { j += 2; continue }
            codeCloseAt(j, end)?.let { j = it + 1; continue }
            linkAt(j, end)?.let { j = it.end; continue }
            if (s[j] == '=' && s[j + 1] == '=') return if (j > from) j else null
            j++
        }
        return null
    }

    private fun runLength(i: Int, end: Int, c: Char): Int {
        var j = i
        while (j < end && s[j] == c) j++
        return j - i
    }

    /**
     * Size (1 to 3) and closer start of an emphasis opened by the [run] of [c] at [i], or `null` when it does not
     * open or is not closed by a run of the same length.
     */
    private fun emphasisAt(i: Int, run: Int, end: Int, c: Char): Pair<Int, Int>? {
        if (run > 3) return null
        val after = i + run
        if (after >= end || s[after].isWhitespace()) return null
        if (c == '_' && i > 0 && s[i - 1].isLetterOrDigit()) return null
        val close = findEmphasisClose(after, end, c, run) ?: return null
        return run to close
    }

    /** A run of exactly [size] [c] that can close an emphasis, searched from [from]; links and code are skipped. */
    private fun findEmphasisClose(from: Int, end: Int, c: Char, size: Int): Int? {
        var j = from
        while (j < end) {
            if (s[j] == '\\') { j += 2; continue }
            codeCloseAt(j, end)?.let { j = it + 1; continue }
            val link = linkAt(j, end)
            if (link != null) { j = link.end; continue }
            if (s[j] == c) {
                val run = runLength(j, end, c)
                val after = j + run
                val closes = run == size && !s[j - 1].isWhitespace() &&
                    (c != '_' || after >= end || !s[after].isLetterOrDigit())
                if (closes) return j
                j = after
                continue
            }
            j++
        }
        return null
    }

    private fun findUnescaped(target: Char, from: Int, end: Int): Int? {
        var j = from
        while (j < end) {
            if (s[j] == '\\') { j += 2; continue }
            if (s[j] == target) return j
            j++
        }
        return null
    }
}
