package at.elitezettl.kanban.card;

/**
 * What happened to a card, from the point of view of the person notified.
 */
public enum NoticeKind {
    /** The card was created with the person as assignee, or moved into the person's lane. */
    ASSIGNED,
    /** The card was moved from the person's lane to another person or to {@code Offen}. */
    UNASSIGNED,
    TEXT,
    DUE,
    PRIORITY,
    DONE,
    REOPENED,
    DELETED
}
