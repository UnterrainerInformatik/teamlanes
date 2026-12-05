package at.elitezettl.kanban.notification;

import java.time.Instant;
import java.time.LocalDate;

import at.elitezettl.kanban.board.BoardName;
import at.elitezettl.kanban.card.CardEntity;
import at.elitezettl.kanban.card.CardPriority;
import at.elitezettl.kanban.card.NoticeKind;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * One change of a card that one person is to be told about, collected until the next mail to that person. Card title,
 * names and the card's text, due date and priority before and after the change are snapshots, so the entry stays
 * readable after the card was deleted, changed again or a person renamed. The card id is no foreign key for the same
 * reason. Rows recorded before the content snapshots existed have them {@code null}.
 */
@Entity
@Table(name = "notification_pending", indexes = @Index(name = "idx_notification_pending_recipient",
        columnList = "recipient"))
public class NotificationPendingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    /** User name of the main account of the person to notify. */
    @Column(nullable = false)
    public String recipient;

    @Column(name = "card_id", nullable = false)
    public long cardId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    public NoticeKind kind;

    /** User name of the acting person's main account. */
    @Column(nullable = false)
    public String actor;

    @Column(name = "actor_name", nullable = false)
    public String actorName;

    /** Display name of the new assignee for {@link NoticeKind#UNASSIGNED}; {@code null} for lane {@code Offen}. */
    @Column(name = "target_name")
    public String targetName;

    @Column(nullable = false, length = BoardName.MAX_LENGTH)
    public String board;

    @Column(nullable = false, length = CardEntity.MAX_TITLE_LENGTH)
    public String title;

    @Column(name = "text_before", columnDefinition = "longtext")
    public String textBefore;

    @Column(name = "text_after", columnDefinition = "longtext")
    public String textAfter;

    @Column(name = "due_before")
    public LocalDate dueBefore;

    @Column(name = "due_after")
    public LocalDate dueAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_before", length = 16)
    public CardPriority priorityBefore;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_after", length = 16)
    public CardPriority priorityAfter;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}
