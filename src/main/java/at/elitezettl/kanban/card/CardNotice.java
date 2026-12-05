package at.elitezettl.kanban.card;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A change of a card that its assignee may be told about by e-mail. Fired inside the changing transaction next to
 * {@code BoardChanged}, only for changes worth a notice (never for a reorder within the same lane); the notification
 * observer listens after the commit, so a rolled-back change is never noticed.
 * <p>
 * When the assignee changed, the previous assignee gets {@link NoticeKind#UNASSIGNED} and the new one
 * {@link NoticeKind#ASSIGNED}, and {@code kinds} is not used; otherwise the assignee gets every kind of {@code kinds}.
 *
 * @param cardId           the card
 * @param board            the card's board
 * @param title            the card's title after the change (before it, for a deleted card)
 * @param actor            user name of the acting person's main account; {@code null} for an anonymous caller
 * @param actorName        display name of the acting person
 * @param previousAssignee user name of the lane the card was in before; {@code null} for {@code Offen} or a new card
 * @param assignee         user name of the lane the card is in after the change, or was in when it was finished or
 *                         deleted; {@code null} for {@code Offen}
 * @param assigneeName     display name of {@code assignee}
 * @param kinds            what changed, when the assignee stayed the same
 * @param textBefore       the card's text before the change (the same as {@code textAfter} unless it was edited)
 * @param textAfter        the card's text after the change (before it, for a deleted card)
 * @param dueBefore        the due date before the change; {@code null} for a parked card
 * @param dueAfter         the due date after the change; {@code null} for a parked card
 * @param priorityBefore   the priority before the change
 * @param priorityAfter    the priority after the change
 */
public record CardNotice(long cardId, String board, String title, String actor, String actorName,
        String previousAssignee, String assignee, String assigneeName, Set<NoticeKind> kinds, String textBefore,
        String textAfter, LocalDate dueBefore, LocalDate dueAfter, CardPriority priorityBefore,
        CardPriority priorityAfter) {

    /** One person to notify of one kind of change. */
    public record Entry(String recipient, NoticeKind kind, String targetName) {
    }

    public CardNotice {
        kinds = Set.copyOf(kinds);
    }

    public boolean assigneeChanged() {
        return !Objects.equals(previousAssignee, assignee);
    }

    /** The persons to notify and of what, before any filtering by actor, address or switch. */
    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        if (assigneeChanged()) {
            if (previousAssignee != null) {
                entries.add(new Entry(previousAssignee, NoticeKind.UNASSIGNED, assigneeName));
            }
            if (assignee != null) {
                entries.add(new Entry(assignee, NoticeKind.ASSIGNED, null));
            }
        } else if (assignee != null) {
            kinds.stream().sorted().forEach(kind -> entries.add(new Entry(assignee, kind, null)));
        }
        return entries;
    }

    /** Whether anybody could be notified. */
    public boolean worthNoticing() {
        return !entries().isEmpty();
    }
}
