package at.elitezettl.kanban.notification;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import at.elitezettl.kanban.card.CardPriority;
import at.elitezettl.kanban.card.NoticeKind;
import at.elitezettl.kanban.language.Language;
import at.elitezettl.kanban.notification.LineDiff.Kind;
import io.quarkus.qute.Location;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.MessageBundles;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Renders the collected notifications of one person into one mail: one entry per card, with every kind of change and
 * every acting person, the card's latest title, its board, a link to the board and the card itself: its text, due
 * date and priority after the last collected change. When these differ from the state before the first collected
 * change, the difference is marked. Rows recorded before the server kept card contents show the title only.
 */
@ApplicationScoped
public class NotificationMail {

    /** Above this many lines a card's text is shortened. */
    static final int MAX_LINES = 60;

    /** Lines shown of a shortened text without changed lines. */
    static final int HEAD_LINES = 20;

    /** Unchanged lines shown around each changed line of a shortened text. */
    static final int CONTEXT_LINES = 2;

    private static final Set<NoticeKind> CONTENT_KINDS = EnumSet.of(NoticeKind.TEXT, NoticeKind.DUE,
            NoticeKind.PRIORITY);

    private static final String LINE_STYLE = "padding: 1px 8px; border-left: 3px solid #ffffff;";
    private static final String ADDED_STYLE = "padding: 1px 8px; background-color: #dafbe1; "
            + "border-left: 3px solid #1a7f37;";
    private static final String REMOVED_STYLE = "padding: 1px 8px; background-color: #ffebe9; "
            + "border-left: 3px solid #cf222e; text-decoration: line-through; color: #59636e;";
    private static final String GAP_STYLE = "padding: 1px 8px; border-left: 3px solid #ffffff; color: #59636e;";
    private static final String LABEL_STYLE = "font-size: 11px; color: #1a7f37;";

    /** A rendered mail. */
    public record Rendered(String subject, String text, String html) {
    }

    /**
     * One card in the mail.
     *
     * @param content the card's text, due date and priority; {@code null} for rows recorded before the server kept them
     */
    public record Entry(String title, String board, String link, List<String> changes, Content content) {
    }

    /**
     * The card in an entry.
     *
     * @param lines             the text without its title line, with change marks
     * @param due               the due date, or the translated "no due date"
     * @param priority          the translated priority
     * @param unchangedInTheEnd whether text, due date or priority were changed and changed back
     * @param shortened         whether only part of the text is shown
     */
    public record Content(List<Line> lines, Value due, Value priority, boolean unchangedInTheEnd,
            boolean shortened) {
    }

    /**
     * One line of a card's text in the mail.
     *
     * @param text  the line for the plain-text part, with its prefix ({@code + }, {@code - } or two spaces)
     * @param html  the rendered line for the HTML part
     * @param style the inline style of the line's block in the HTML part
     */
    public record Line(String text, String html, String style) {
    }

    /**
     * A due date or priority; {@code old} is the value before the change, {@code null} when it did not change.
     */
    public record Value(String old, String now) {

        public boolean changed() {
            return old != null;
        }
    }

    /** A kind of change with its target, the unit the acting persons are merged into. */
    private record Change(NoticeKind kind, String targetName) {
    }

    /** Text, due date and priority of a card at one moment. */
    private record State(String text, LocalDate due, CardPriority priority) {
    }

    @Location("notification.txt")
    Template text;

    @Location("notification.html")
    Template html;

    @Inject
    MailSettings settings;

    /** @param rows the pending rows of one person, oldest first */
    public Rendered render(List<NotificationPendingEntity> rows, Language language) {
        NotificationMessages messages = MessageBundles.get(NotificationMessages.class,
                Localized.Literal.of(language.tag()));
        List<Entry> entries = entries(rows, messages, language);
        String subject = messages.subject(entries.size());
        return new Rendered(subject, data(text.instance(), subject, entries, messages, language).render(),
                data(html.instance(), subject, entries, messages, language).render());
    }

    private List<Entry> entries(List<NotificationPendingEntity> rows, NotificationMessages messages,
            Language language) {
        Map<Long, List<NotificationPendingEntity>> byCard = new LinkedHashMap<>();
        rows.forEach(row -> byCard.computeIfAbsent(row.cardId, id -> new ArrayList<>()).add(row));
        List<Entry> entries = new ArrayList<>();
        for (List<NotificationPendingEntity> cardRows : byCard.values()) {
            NotificationPendingEntity latest = cardRows.getLast();
            Map<Change, Set<String>> actors = new LinkedHashMap<>();
            cardRows.forEach(row -> actors.computeIfAbsent(new Change(row.kind, row.targetName),
                    change -> new LinkedHashSet<>()).add(row.actorName));
            List<String> changes = actors.entrySet().stream()
                    .map(change -> phrase(messages, change.getKey(), String.join(", ", change.getValue())))
                    .toList();
            entries.add(new Entry(latest.title, latest.board, settings.publicUrl() + "/" + latest.board, changes,
                    content(cardRows, messages, language)));
        }
        return entries;
    }

    /**
     * The card of an entry: the state before the oldest and after the newest row that carry snapshots; {@code null}
     * when no row carries one.
     */
    static Content content(List<NotificationPendingEntity> cardRows, NotificationMessages messages,
            Language language) {
        List<NotificationPendingEntity> withContent = cardRows.stream().filter(row -> row.textAfter != null)
                .toList();
        if (withContent.isEmpty()) {
            return null;
        }
        NotificationPendingEntity first = withContent.getFirst();
        NotificationPendingEntity last = withContent.getLast();
        State before = new State(first.textBefore, first.dueBefore, first.priorityBefore);
        State after = new State(last.textAfter, last.dueAfter, last.priorityAfter);
        boolean marked = !before.equals(after);
        boolean unchangedInTheEnd = !marked && cardRows.stream().anyMatch(row -> CONTENT_KINDS.contains(row.kind));
        List<String> oldLines = LineDiff.lines(before.text());
        List<String> newLines = LineDiff.lines(after.text());
        List<LineDiff.Line> diff = marked
                ? LineDiff.diff(oldLines, newLines)
                : newLines.stream().map(line -> new LineDiff.Line(Kind.UNCHANGED, line)).toList();
        List<Line> lines = lines(diff, oldLines, newLines, messages);
        boolean shortened = lines.size() > MAX_LINES;
        if (shortened) {
            lines = shorten(lines, diff.subList(diff.size() - lines.size(), diff.size()));
        }
        DateTimeFormatter dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.forLanguageTag(language.tag()));
        String oldDue = before.due() == null ? messages.noDue() : dates.format(before.due());
        String newDue = after.due() == null ? messages.noDue() : dates.format(after.due());
        String oldPriority = priority(messages, before.priority());
        String newPriority = priority(messages, after.priority());
        return new Content(lines,
                new Value(marked && !Objects.equals(before.due(), after.due()) ? oldDue : null, newDue),
                new Value(marked && before.priority() != after.priority() ? oldPriority : null, newPriority),
                unchangedInTheEnd, shortened);
    }

    /**
     * The mail lines of a comparison without the title line: the first non-blank line, and blank lines before it,
     * are left out when unchanged, since the entry's header shows the title. A changed title stays, as the old title
     * removed and the new one added.
     */
    private static List<Line> lines(List<LineDiff.Line> diff, List<String> oldLines, List<String> newLines,
            NotificationMessages messages) {
        Set<Integer> oldCode = MailMarkdown.codeBlockLines(oldLines, firstNonBlank(oldLines) + 1);
        Set<Integer> newCode = MailMarkdown.codeBlockLines(newLines, firstNonBlank(newLines) + 1);
        int skip = 0;
        while (skip < diff.size() && diff.get(skip).kind() == Kind.UNCHANGED && diff.get(skip).text().isBlank()) {
            skip++;
        }
        if (skip < diff.size() && diff.get(skip).kind() == Kind.UNCHANGED) {
            skip++;
        } else {
            skip = 0;
        }
        List<Line> lines = new ArrayList<>();
        int oldIndex = 0;
        int newIndex = 0;
        for (int index = 0; index < diff.size(); index++) {
            LineDiff.Line line = diff.get(index);
            boolean inCode = line.kind() == Kind.REMOVED ? oldCode.contains(oldIndex) : newCode.contains(newIndex);
            if (line.kind() != Kind.ADDED) {
                oldIndex++;
            }
            if (line.kind() != Kind.REMOVED) {
                newIndex++;
            }
            if (index >= skip) {
                lines.add(line(line, inCode, messages));
            }
        }
        return lines;
    }

    private static int firstNonBlank(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            if (!lines.get(index).isBlank()) {
                return index;
            }
        }
        return lines.size();
    }

    private static Line line(LineDiff.Line line, boolean inCode, NotificationMessages messages) {
        String html = inCode ? MailMarkdown.codeLine(line.text()) : MailMarkdown.line(line.text());
        return switch (line.kind()) {
            case UNCHANGED -> new Line("  " + line.text(), html, LINE_STYLE);
            case ADDED -> new Line("+ " + line.text(), html, ADDED_STYLE);
            case REMOVED -> new Line("- " + line.text(), html, REMOVED_STYLE);
            case TICKED -> marked(line.text(), html, messages.ticked());
            case UNTICKED -> marked(line.text(), html, messages.unticked());
        };
    }

    private static Line marked(String text, String html, String label) {
        return new Line("+ " + text + " (" + label + ")", html + "&nbsp;&nbsp;<span style=\"" + LABEL_STYLE + "\">"
                + MailMarkdown.escape(label) + "</span>", ADDED_STYLE);
    }

    /**
     * A long text: the changed lines with {@value #CONTEXT_LINES} unchanged lines around each, {@code …} between the
     * pieces, or without changed lines its first {@value #HEAD_LINES} lines.
     *
     * @param marks the comparison lines {@code lines} were made from, index for index
     */
    private static List<Line> shorten(List<Line> lines, List<LineDiff.Line> marks) {
        boolean[] keep = new boolean[lines.size()];
        boolean anyChange = false;
        for (int index = 0; index < marks.size(); index++) {
            if (marks.get(index).changed()) {
                anyChange = true;
                for (int near = Math.max(0, index - CONTEXT_LINES);
                        near <= Math.min(lines.size() - 1, index + CONTEXT_LINES); near++) {
                    keep[near] = true;
                }
            }
        }
        if (!anyChange) {
            return List.copyOf(lines.subList(0, HEAD_LINES));
        }
        List<Line> shortened = new ArrayList<>();
        boolean gap = false;
        for (int index = 0; index < lines.size(); index++) {
            // A gap before the first kept line shows as well, so the reader sees that lines are missing
            if (keep[index]) {
                if (gap) {
                    shortened.add(new Line("  …", "…", GAP_STYLE));
                }
                shortened.add(lines.get(index));
                gap = false;
            } else {
                gap = true;
            }
        }
        if (gap) {
            shortened.add(new Line("  …", "…", GAP_STYLE));
        }
        return shortened;
    }

    private static String priority(NotificationMessages messages, CardPriority priority) {
        if (priority == null) {
            return messages.priorityNormal();
        }
        return switch (priority) {
            case NORMAL -> messages.priorityNormal();
            case HIGH -> messages.priorityHigh();
            case PARKED -> messages.priorityParked();
        };
    }

    private static String phrase(NotificationMessages messages, Change change, String actors) {
        return switch (change.kind()) {
            case ASSIGNED -> messages.assigned(actors);
            case UNASSIGNED -> messages.unassigned(Objects.requireNonNullElse(change.targetName(),
                    messages.openLane()), actors);
            case TEXT -> messages.text(actors);
            case DUE -> messages.due(actors);
            case PRIORITY -> messages.priority(actors);
            case DONE -> messages.done(actors);
            case REOPENED -> messages.reopened(actors);
            case DELETED -> messages.deleted(actors);
        };
    }

    private static TemplateInstance data(TemplateInstance instance, String subject, List<Entry> entries,
            NotificationMessages messages, Language language) {
        return instance.data("subject", subject)
                .data("language", language.tag())
                .data("intro", messages.intro())
                .data("entries", entries)
                .data("boardLabel", messages.boardLabel())
                .data("dueLabel", messages.dueLabel())
                .data("priorityLabel", messages.priorityLabel())
                .data("unchangedInTheEnd", messages.unchangedInTheEnd())
                .data("shortened", messages.shortened())
                .data("openBoard", messages.openBoard())
                .data("footer", messages.footer());
    }
}
