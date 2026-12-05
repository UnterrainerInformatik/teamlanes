package at.elitezettl.kanban.card;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.fasterxml.jackson.annotation.JsonInclude;

import at.elitezettl.kanban.lane.LaneEntity;

/**
 * A card as the API returns it. Every field except {@code text}, {@code assignee}, {@code position},
 * {@code priority} and {@code dueDate} is set by the server; {@code checklistTotal} and {@code checklistDone} are
 * counted from {@code text} and {@code overdue} from {@code dueDate} on every read (see
 * {@link CardRules#checklist(String)} and {@link CardRules#isOverdue}). A parked card has no {@code dueDate} and
 * {@code dueInDays}. {@code unread} is relative to
 * the caller (see {@link CardRules#unread}). {@code personalLane} is the name of the personal lane the assignee keeps
 * the card in, or {@code null} (see {@code PersonalLabels}). {@code foreign} is set only in a board snapshot: whether the card belongs
 * to another board than the one shown; elsewhere it is {@code null} and left out of the JSON. {@code lastAssignee} and
 * {@code lastAssigneeName} name the person whose lane a done card was in when it was finished (the main account for a
 * secondary account's lane); {@code null} for an open card and for one finished in {@code Offen}.
 */
public record CardDto(long id, String text, String title, String board, String assignee, Integer position, CardPriority priority,
        long ageDays, boolean overdue, LocalDate dueDate, Integer dueInDays, int checklistTotal,
        int checklistDone, boolean unread, String personalLane, boolean done, Instant createdAt, String createdBy, String createdByName, Instant updatedAt,
        String updatedBy, Instant doneAt, String doneBy, String lastAssignee, String lastAssigneeName,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean foreign) {

    /**
     * @param today  the current calendar day in the board's time zone {@code zone}
     * @param unread       {@link CardRules#unread} for the caller
     * @param personalLane the assignee's personal lane of the card, or {@code null}
     */
    public static CardDto of(CardEntity card, LocalDate today, ZoneId zone, boolean unread, String personalLane) {
        String assignee = card.done
                ? card.lastLane == null ? null : card.lastLane.username
                : card.lane == null ? null : card.lane.username;
        boolean parked = card.priority == CardPriority.PARKED;
        LocalDate dueDate = parked ? null : card.dueDate;
        LaneEntity last = card.done && card.lastLane != null ? card.lastLane.mainLane() : null;
        CardRules.Checklist checklist = CardRules.checklist(card.text);
        return new CardDto(card.id, card.text, card.title, card.board, assignee, card.position, card.priority,
                CardRules.ageDays(card.createdAt, today, zone), CardRules.isOverdue(card, today), dueDate, CardRules.dueInDays(dueDate, today),
                checklist.total(), checklist.done(), unread, card.done ? null : personalLane, card.done, card.createdAt, card.createdBy, card.createdByName,
                card.updatedAt, card.updatedBy, card.doneAt, card.doneBy, last == null ? null : last.username,
                last == null ? null : last.displayName(), null);
    }

    /** This card as shown on board {@code shownBoard}, with {@code foreign} set. */
    public CardDto shownOn(String shownBoard) {
        return new CardDto(id, text, title, board, assignee, position, priority, ageDays, overdue,
                dueDate, dueInDays, checklistTotal, checklistDone, unread, personalLane, done, createdAt, createdBy, createdByName,
                updatedAt, updatedBy, doneAt, doneBy, lastAssignee, lastAssigneeName, !shownBoard.equals(board));
    }
}
