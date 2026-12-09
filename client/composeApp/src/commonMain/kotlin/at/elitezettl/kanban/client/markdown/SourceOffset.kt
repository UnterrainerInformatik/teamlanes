package at.elitezettl.kanban.client.markdown

/**
 * The offset in [source] that matches [renderedOffset] in [rendered], the text [renderMarkdown] made of [source] with
 * [titleLine] (code blocks found in [source] itself, as [renderMarkdown] does by default).
 *
 * Every source line is one rendered line, so the line is found by counting line breaks. Within the line the
 * placeholders (indent, bullet, checkbox) and a numbered item's number map to the start of the line's text; every
 * other rendered character up to the clicked one is searched forward in the source line, and the result stands right
 * in front of the clicked character, so the markers hidden in the rendered view (`**`, `==🔴`, `[`, escapes) are
 * skipped. The end of a rendered line maps to the end of the source line. Lines
 * of a code block are shown as written and map column by column.
 */
fun sourceOffset(source: String, rendered: String, renderedOffset: Int, titleLine: Int? = null): Int {
    val offset = renderedOffset.coerceIn(0, rendered.length)
    val lineIndex = rendered.substring(0, offset).count { it == '\n' }
    val renderedLineStart = rendered.lastIndexOf('\n', offset - 1) + 1
    val renderedLineEnd = rendered.indexOf('\n', offset).let { if (it < 0) rendered.length else it }
    val lines = source.split('\n')
    if (lineIndex >= lines.size) return source.length
    val line = lines[lineIndex]
    val lineStart = lines.take(lineIndex).sumOf { it.length + 1 }
    val column = offset - renderedLineStart
    if (lineIndex in codeBlockLines(lines, firstLine = (titleLine ?: -1) + 1)) {
        return lineStart + column.coerceAtMost(line.length)
    }
    if (offset == renderedLineEnd) return lineStart + line.length
    var pointer = contentStart(line)
    val textStart = renderedLineStart + renderedPrefixLength(parseMarkdownLine(line))
    if (offset < textStart) return lineStart + pointer
    for (index in textStart until offset) {
        val found = line.indexOf(rendered[index], pointer)
        if (found >= 0) pointer = found + 1
    }
    // Right in front of the clicked character, behind the markers that open its style
    val next = line.indexOf(rendered[offset], pointer)
    return lineStart + if (next >= 0) next else pointer
}

/** The rendered characters in front of a line's text: indent placeholders, then a bullet, checkbox or number. */
private fun renderedPrefixLength(line: MarkdownLine): Int = line.indent + when (val block = line.block) {
    Block.Bullet, is Block.Checkbox -> 1
    is Block.Numbered -> block.number.length + 1
    is Block.Heading, Block.Plain -> 0
}
