package at.elitezettl.kanban.card;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import at.elitezettl.kanban.common.ApiException;

/**
 * Derived values and field rules shared by create and patch.
 */
public final class CardRules {

    /** Days from today (the creation date on create) to the default deadline. */
    public static final int DEFAULT_DUE_DAYS = 7;

    /**
     * A checklist item: after leading spaces or tabs a list marker, a space and a checkbox, then a space or the end
     * of the line. The checkbox part of {@code LIST_ITEM} in the web client's {@code markdown/MarkdownLine.kt},
     * required instead of optional; when one of them changes, change the other too.
     */
    private static final Pattern CHECKLIST_ITEM = Pattern.compile("^[ \\t]*[-*+] \\[([ xX])\\](?: |$)");

    /**
     * A code fence: three backticks, optionally a language word, trailing blanks. {@code CODE_FENCE} and
     * {@code codeBlockLines} in the web client's {@code markdown/MarkdownLine.kt} use the same rule; when one of them
     * changes, change the other too.
     */
    private static final Pattern CODE_FENCE = Pattern.compile("^```[A-Za-z0-9_+#.-]*[ \\t]*$");

    private CardRules() {
    }

    /** The number of checklist items of a text and how many of them are ticked. */
    public record Checklist(int total, int done) {
    }

    /** The first non-blank line, trimmed. */
    public static String title(String text) {
        return text.lines().map(String::strip).filter(line -> !line.isEmpty()).findFirst().orElse("");
    }

    /**
     * Counts the checklist items of {@code text}, one per matching line outside a code block; {@code [x]} and
     * {@code [X]} are ticked.
     */
    public static Checklist checklist(String text) {
        List<String> lines = text.lines().toList();
        boolean[] code = codeBlockLines(lines);
        int total = 0;
        int done = 0;
        for (int index = 0; index < lines.size(); index++) {
            if (code[index]) {
                continue;
            }
            Matcher matcher = CHECKLIST_ITEM.matcher(lines.get(index));
            if (matcher.find()) {
                total++;
                if (!matcher.group(1).equals(" ")) {
                    done++;
                }
            }
        }
        return new Checklist(total, done);
    }

    /**
     * Marks the lines of closed code blocks: both fences and everything between them. Fences pair top-down after the
     * title (the first non-blank line, never a fence); a last fence without a partner opens no block.
     */
    static boolean[] codeBlockLines(List<String> lines) {
        boolean[] code = new boolean[lines.size()];
        int title = 0;
        while (title < lines.size() && lines.get(title).isBlank()) {
            title++;
        }
        int open = -1;
        for (int index = title + 1; index < lines.size(); index++) {
            if (!CODE_FENCE.matcher(lines.get(index)).matches()) {
                continue;
            }
            if (open < 0) {
                open = index;
            } else {
                Arrays.fill(code, open, index + 1, true);
                open = -1;
            }
        }
        return code;
    }

    /** The calendar day of {@code createdAt} in the board's time zone. */
    public static LocalDate createdDate(Instant createdAt, ZoneId zone) {
        return LocalDate.ofInstant(createdAt, zone);
    }

    /** Calendar days from the creation date to {@code today}, never negative. */
    public static long ageDays(Instant createdAt, LocalDate today, ZoneId zone) {
        return Math.max(0, ChronoUnit.DAYS.between(createdDate(createdAt, zone), today));
    }

    /** Open, not parked, and {@code today} is later than the due date. */
    public static boolean isOverdue(CardEntity card, LocalDate today) {
        return !card.done && card.priority != CardPriority.PARKED && card.dueDate != null
                && today.isAfter(card.dueDate);
    }

    /**
     * Whether {@code user} has news on the card: it is open, another user changed its content last, and {@code user}
     * has not read it since ({@code readAt} is {@code null} when never). Cards without a recorded content change
     * (from before read marks existed) are read for everybody, and an anonymous caller ({@code user} {@code null},
     * open mode) has nothing unread.
     */
    public static boolean unread(CardEntity card, String user, Instant readAt) {
        return user != null && !card.done && card.contentChangedAt != null && !Objects.equals(user, card.contentChangedBy)
                && (readAt == null || readAt.isBefore(card.contentChangedAt));
    }

    /** Calendar days from {@code today} to {@code dueDate}, negative when overdue; {@code null} without a due date. */
    public static Integer dueInDays(LocalDate dueDate, LocalDate today) {
        return dueDate == null ? null : Math.toIntExact(ChronoUnit.DAYS.between(today, dueDate));
    }

    /** The default deadline counted from {@code from}: the creation date on create, otherwise today. */
    public static LocalDate defaultDueDate(LocalDate from) {
        return from.plusDays(DEFAULT_DUE_DAYS);
    }

    /**
     * A card whose resulting priority is {@code parked} takes no due date.
     *
     * @param dueDate the due date sent, {@code null} when absent or sent as {@code null}
     * @throws ApiException 400 naming {@code dueDate} when one is given
     */
    public static void checkParked(LocalDate dueDate) {
        if (dueDate != null) {
            throw ApiException.badRequest("dueDate",
                    "A parked card has no due date; leave dueDate out or choose priority normal or high.");
        }
    }

    /**
     * @return the parsed date, or {@code null} for {@code null}
     * @throws ApiException 400 naming {@code dueDate} when it is not a valid {@code YYYY-MM-DD} date
     */
    public static LocalDate validDueDate(String dueDate) {
        if (dueDate == null) {
            return null;
        }
        try {
            return LocalDate.parse(dueDate);
        } catch (DateTimeParseException e) {
            throw dueDateError();
        }
    }

    static ApiException dueDateError() {
        return ApiException.badRequest("dueDate", "dueDate must be a calendar date YYYY-MM-DD or null.");
    }

    /**
     * @return the text trimmed
     * @throws ApiException 400 naming {@code text} when it is missing, blank, too long or its first line is too long
     */
    public static String validText(String text) {
        if (text == null || text.isBlank()) {
            throw ApiException.badRequest("text", "The text must not be empty.");
        }
        String trimmed = text.strip();
        if (trimmed.length() > CardEntity.MAX_TEXT_LENGTH) {
            throw ApiException.badRequest("text",
                    "The text must not be longer than " + CardEntity.MAX_TEXT_LENGTH + " characters.");
        }
        if (title(trimmed).length() > CardEntity.MAX_TITLE_LENGTH) {
            throw ApiException.badRequest("text",
                    "The first line must not be longer than " + CardEntity.MAX_TITLE_LENGTH + " characters.");
        }
        return trimmed;
    }

    /** The answer to a request that still sends the removed stale threshold. */
    public static ApiException staleAfterDaysRemoved() {
        return ApiException.badRequest("staleAfterDays", "staleAfterDays no longer exists; a card has one deadline, "
                + "send it as dueDate (YYYY-MM-DD).");
    }

    /**
     * @return the priority, {@link CardPriority#NORMAL} for {@code null}
     * @throws ApiException 400 naming {@code priority} when it is not {@code normal}, {@code high} or {@code parked}
     */
    public static CardPriority validPriority(String priority) {
        if (priority == null) {
            return CardPriority.NORMAL;
        }
        return switch (priority) {
            case "normal" -> CardPriority.NORMAL;
            case "high" -> CardPriority.HIGH;
            case "parked" -> CardPriority.PARKED;
            default -> throw priorityError();
        };
    }

    static ApiException priorityError() {
        return ApiException.badRequest("priority", "priority must be normal, high or parked.");
    }
}
