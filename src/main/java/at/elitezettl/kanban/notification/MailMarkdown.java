package at.elitezettl.kanban.notification;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders card text lines into mail HTML with the Markdown subset of the web client (see the web-markdown spec and
 * {@code markdown/MarkdownLine.kt} in the web client, whose parser this follows): headings, bullet, numbered and
 * checkbox items, bold, italic, colour highlights, links, inline code and fenced code blocks. Everything else stays as
 * written. All text is escaped, links only take {@code https://}, {@code http://} and {@code mailto:} addresses, and
 * all styling is inline, so mail programs show it without a style sheet. Checkboxes and bullets are characters.
 */
final class MailMarkdown {

    /** Background of {@code ==…==} highlights per colour emoji, the light-theme colours of the web client. */
    private enum Highlight {
        RED("🔴", "#ffb8b8"),
        ORANGE("🟠", "#ffcf99"),
        YELLOW("🟡", "#fff08a"),
        GREEN("🟢", "#c8efc0"),
        BLUE("🔵", "#c9dfff"),
        PURPLE("🟣", "#e6d2ff"),
        BROWN("🟤", "#dcc3ae"),
        GREY("⚫", "#dcdde0");

        final String emoji;
        final String background;

        Highlight(String emoji, String background) {
            this.emoji = emoji;
            this.background = background;
        }
    }

    /** Variation selector 16, which may follow an emoji and is consumed with it. */
    private static final char EMOJI_PRESENTATION = '️';

    static final String MUTED = "#59636e";

    private static final String CODE_STYLE = "font-family: Consolas, Menlo, 'Courier New', monospace; "
            + "background-color: #eff1f3; padding: 0 3px;";

    private static final String LINK_STYLE = "color: #0969da; text-decoration: underline;";

    /** Indentation of one list level. */
    private static final String INDENT = "&nbsp;&nbsp;&nbsp;&nbsp;";

    private static final int MAX_INDENT = 3;

    private static final Pattern LIST_ITEM = Pattern.compile("^([ \\t]*)([-*+]) (?:\\[([ xX])\\](?: |$))?");
    private static final Pattern NUMBERED_ITEM = Pattern.compile("^([ \\t]*)(\\d{1,9}\\.) ");
    private static final Pattern HEADING = Pattern.compile("^(#{1,6}) ");
    private static final Pattern CODE_FENCE = Pattern.compile("^```[A-Za-z0-9_+#.-]*[ \\t]*$");

    private static final String ESCAPABLE = "\\*_=[]()#-+.!`";
    private static final List<String> SAFE_SCHEMES = List.of("https://", "http://", "mailto:");
    private static final List<String> BARE_SCHEMES = List.of("https://", "http://");

    private MailMarkdown() {
    }

    /**
     * Indices of the lines of closed code blocks: both fences and everything between them. Fences pair top-down from
     * {@code firstLine} on; a last fence without a partner opens no block.
     */
    static Set<Integer> codeBlockLines(List<String> lines, int firstLine) {
        Set<Integer> block = new HashSet<>();
        Integer open = null;
        for (int index = Math.max(firstLine, 0); index < lines.size(); index++) {
            if (!CODE_FENCE.matcher(lines.get(index)).matches()) {
                continue;
            }
            if (open == null) {
                open = index;
            } else {
                for (int i = open; i <= index; i++) {
                    block.add(i);
                }
                open = null;
            }
        }
        return block;
    }

    /**
     * The HTML of one line of a closed code block: a fence shows no text, any other line is shown as written in the
     * monospace font. Leading spaces and runs of spaces are kept, single spaces between words still let it wrap.
     */
    static String codeLine(String line) {
        if (CODE_FENCE.matcher(line).matches()) {
            return "&nbsp;";
        }
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\t') {
                kept.append('\u0001');
            } else if (c == ' ' && (i == 0 || line.charAt(i - 1) == ' ' || line.charAt(i - 1) == '\t')) {
                kept.append('\u0002');
            } else {
                kept.append(c);
            }
        }
        String text = escape(kept.toString()).replace("\u0001", INDENT).replace("\u0002", "&nbsp;");
        return "<span style=\"" + CODE_STYLE + "\">" + (text.isEmpty() ? "&nbsp;" : text) + "</span>";
    }

    /** The HTML of one line outside a code block; an empty line gives a non-breaking space, so it keeps its height. */
    static String line(String line) {
        Matcher heading = HEADING.matcher(line);
        if (heading.find()) {
            int level = heading.group(1).length();
            String size = level == 1 ? "16px" : level == 2 ? "15px" : "14px";
            return "<span style=\"font-weight: bold; font-size: " + size + ";\">"
                    + inline(line.substring(heading.end())) + "</span>";
        }
        Matcher item = LIST_ITEM.matcher(line);
        if (item.find()) {
            String indent = indent(item.group(1));
            String rest = inline(line.substring(item.end()));
            String box = item.group(3);
            if (box == null) {
                return indent + "&bull;&nbsp;" + rest;
            }
            if (box.equals(" ")) {
                return indent + "&#9744;&nbsp;" + rest;
            }
            return indent + "&#9745;&nbsp;<span style=\"color: " + MUTED + ";\">" + rest + "</span>";
        }
        Matcher numbered = NUMBERED_ITEM.matcher(line);
        if (numbered.find()) {
            return indent(numbered.group(1)) + numbered.group(2) + "&nbsp;" + inline(line.substring(numbered.end()));
        }
        String html = inline(line);
        return html.isEmpty() ? "&nbsp;" : html;
    }

    /** One level per two spaces or one tab, at most {@value #MAX_INDENT}. */
    private static String indent(String leading) {
        long tabs = leading.chars().filter(c -> c == '\t').count();
        long spaces = leading.length() - tabs;
        return INDENT.repeat((int) Math.min(tabs + spaces / 2, MAX_INDENT));
    }

    /** The inline markup of {@code text} as HTML. */
    static String inline(String text) {
        StringBuilder html = new StringBuilder();
        for (Span span : new InlineParser(text).parse(0, text.length(), Span.PLAIN)) {
            html.append(span.html());
        }
        return html.toString();
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /** A run of text with one style; {@code link} is the address when the run is a link. */
    private record Span(String text, boolean bold, boolean italic, Highlight highlight, String link, boolean code) {

        static final Span PLAIN = new Span("", false, false, null, null, false);

        Span withText(String value) {
            return new Span(value, bold, italic, highlight, link, code);
        }

        Span withCode(String value) {
            return new Span(value, bold, italic, highlight, link, true);
        }

        Span withLink(String address) {
            return new Span(text, bold, italic, highlight, address, code);
        }

        Span withHighlight(Highlight value) {
            return new Span(text, bold, italic, value, link, code);
        }

        Span withEmphasis(int size) {
            return new Span(text, bold || size >= 2, italic || size != 2, highlight, link, code);
        }

        String html() {
            String html = escape(text);
            if (code) {
                html = "<span style=\"" + CODE_STYLE + "\">" + html + "</span>";
            }
            if (italic) {
                html = "<i>" + html + "</i>";
            }
            if (bold) {
                html = "<b>" + html + "</b>";
            }
            if (highlight != null) {
                html = "<span style=\"background-color: " + highlight.background + ";\">" + html + "</span>";
            }
            if (link != null) {
                html = "<a href=\"" + escape(link) + "\" style=\"" + LINK_STYLE + "\">" + html + "</a>";
            }
            return html;
        }
    }

    private record Link(int end, String address, Integer labelStart, int labelEnd) {
    }

    /** Port of the web client's inline parser; see {@code InlineParser} in {@code MarkdownLine.kt}. */
    private static final class InlineParser {

        private final String s;

        InlineParser(String s) {
            this.s = s;
        }

        List<Span> parse(int start, int end, Span style) {
            List<Span> out = new ArrayList<>();
            StringBuilder buffer = new StringBuilder();
            int i = start;
            while (i < end) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < end && ESCAPABLE.indexOf(s.charAt(i + 1)) >= 0) {
                    buffer.append(s.charAt(i + 1));
                    i += 2;
                    continue;
                }
                Integer codeClose = codeCloseAt(i, end);
                if (codeClose != null) {
                    flush(out, buffer, style);
                    out.add(style.withCode(s.substring(i + 1, codeClose)));
                    i = codeClose + 1;
                    continue;
                }
                if (c == '`' && i + 1 < end && s.charAt(i + 1) == '`') {
                    buffer.append("``");
                    i += 2;
                    continue;
                }
                Link link = linkAt(i, end);
                if (link != null) {
                    flush(out, buffer, style);
                    Span linked = style.withLink(link.address());
                    if (link.labelStart() == null) {
                        out.add(linked.withText(s.substring(i, link.end())));
                    } else {
                        out.addAll(parse(link.labelStart(), link.labelEnd(), linked));
                    }
                    i = link.end();
                    continue;
                }
                if (c == '=' && i + 1 < end && s.charAt(i + 1) == '=') {
                    Integer close = findHighlightClose(i + 2, end);
                    if (close != null) {
                        flush(out, buffer, style);
                        Highlight color = Highlight.YELLOW;
                        int contentStart = i + 2;
                        for (Highlight candidate : Highlight.values()) {
                            if (s.startsWith(candidate.emoji, i + 2)) {
                                color = candidate;
                                contentStart = i + 2 + candidate.emoji.length();
                                if (contentStart < s.length() && s.charAt(contentStart) == EMOJI_PRESENTATION) {
                                    contentStart++;
                                }
                                break;
                            }
                        }
                        out.addAll(parse(contentStart, close, style.withHighlight(color)));
                        i = close + 2;
                        continue;
                    }
                    buffer.append("==");
                    i += 2;
                    continue;
                }
                if (c == '*' || c == '_') {
                    int run = runLength(i, end, c);
                    int[] emphasis = emphasisAt(i, run, end, c);
                    if (emphasis != null) {
                        flush(out, buffer, style);
                        int size = emphasis[0];
                        int close = emphasis[1];
                        out.addAll(parse(i + size, close, style.withEmphasis(size)));
                        i = close + size;
                        continue;
                    }
                    buffer.append(s, i, i + run);
                    i += run;
                    continue;
                }
                buffer.append(c);
                i++;
            }
            flush(out, buffer, style);
            return out;
        }

        private static void flush(List<Span> out, StringBuilder buffer, Span style) {
            if (!buffer.isEmpty()) {
                out.add(style.withText(buffer.toString()));
            }
            buffer.setLength(0);
        }

        private Integer codeCloseAt(int i, int end) {
            if (s.charAt(i) != '`') {
                return null;
            }
            int close = s.indexOf('`', i + 1);
            return close > i + 1 && close < end ? close : null;
        }

        private Link linkAt(int i, int end) {
            char c = s.charAt(i);
            if (c == '[') {
                Integer labelEnd = findUnescaped(']', i + 1, end);
                if (labelEnd == null || labelEnd == i + 1 || labelEnd + 1 >= end || s.charAt(labelEnd + 1) != '(') {
                    return null;
                }
                int addressStart = labelEnd + 2;
                int depth = 0;
                int j = addressStart;
                while (j < end) {
                    char ch = s.charAt(j);
                    if (ch == '(') {
                        depth++;
                    } else if (ch == ')') {
                        if (depth == 0) {
                            break;
                        }
                        depth--;
                    }
                    if (Character.isWhitespace(ch)) {
                        return null;
                    }
                    j++;
                }
                if (j >= end) {
                    return null;
                }
                String address = s.substring(addressStart, j);
                String lower = address.toLowerCase(Locale.ROOT);
                if (SAFE_SCHEMES.stream().noneMatch(
                        scheme -> lower.startsWith(scheme) && address.length() > scheme.length())) {
                    return null;
                }
                return new Link(j + 1, address, i + 1, labelEnd);
            }
            if (c != 'h' && c != 'H') {
                return null;
            }
            if (i > 0 && !Character.isWhitespace(s.charAt(i - 1)) && s.charAt(i - 1) != '(') {
                return null;
            }
            String scheme = BARE_SCHEMES.stream().filter(candidate -> s.regionMatches(true, i, candidate, 0,
                    candidate.length())).findFirst().orElse(null);
            if (scheme == null) {
                return null;
            }
            int j = i + scheme.length();
            while (j < end && !Character.isWhitespace(s.charAt(j)) && "…<>\"".indexOf(s.charAt(j)) < 0) {
                j++;
            }
            while (j > i + scheme.length()) {
                char last = s.charAt(j - 1);
                String candidate = s.substring(i, j);
                boolean unbalanced = last == ')' && count(candidate, '(') < count(candidate, ')');
                if (".,;:!?*_".indexOf(last) >= 0 || unbalanced) {
                    j--;
                } else {
                    break;
                }
            }
            if (j == i + scheme.length()) {
                return null;
            }
            return new Link(j, s.substring(i, j), null, j);
        }

        private static long count(String text, char c) {
            return text.chars().filter(ch -> ch == c).count();
        }

        private Integer findHighlightClose(int from, int end) {
            int j = from;
            while (j + 1 < end) {
                if (s.charAt(j) == '\\') {
                    j += 2;
                    continue;
                }
                Integer code = codeCloseAt(j, end);
                if (code != null) {
                    j = code + 1;
                    continue;
                }
                Link link = linkAt(j, end);
                if (link != null) {
                    j = link.end();
                    continue;
                }
                if (s.charAt(j) == '=' && s.charAt(j + 1) == '=') {
                    return j > from ? j : null;
                }
                j++;
            }
            return null;
        }

        private int runLength(int i, int end, char c) {
            int j = i;
            while (j < end && s.charAt(j) == c) {
                j++;
            }
            return j - i;
        }

        /** Size (1 to 3) and closer start of an emphasis opened at {@code i}, or {@code null}. */
        private int[] emphasisAt(int i, int run, int end, char c) {
            if (run > 3) {
                return null;
            }
            int after = i + run;
            if (after >= end || Character.isWhitespace(s.charAt(after))) {
                return null;
            }
            if (c == '_' && i > 0 && Character.isLetterOrDigit(s.charAt(i - 1))) {
                return null;
            }
            Integer close = findEmphasisClose(after, end, c, run);
            return close == null ? null : new int[] { run, close };
        }

        private Integer findEmphasisClose(int from, int end, char c, int size) {
            int j = from;
            while (j < end) {
                if (s.charAt(j) == '\\') {
                    j += 2;
                    continue;
                }
                Integer code = codeCloseAt(j, end);
                if (code != null) {
                    j = code + 1;
                    continue;
                }
                Link link = linkAt(j, end);
                if (link != null) {
                    j = link.end();
                    continue;
                }
                if (s.charAt(j) == c) {
                    int run = runLength(j, end, c);
                    int after = j + run;
                    boolean closes = run == size && !Character.isWhitespace(s.charAt(j - 1))
                            && (c != '_' || after >= end || !Character.isLetterOrDigit(s.charAt(after)));
                    if (closes) {
                        return j;
                    }
                    j = after;
                    continue;
                }
                j++;
            }
            return null;
        }

        private Integer findUnescaped(char target, int from, int end) {
            int j = from;
            while (j < end) {
                if (s.charAt(j) == '\\') {
                    j += 2;
                    continue;
                }
                if (s.charAt(j) == target) {
                    return j;
                }
                j++;
            }
            return null;
        }
    }
}
