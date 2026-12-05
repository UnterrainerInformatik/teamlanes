package at.elitezettl.kanban.card;

import java.io.Serializable;
import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/**
 * When a user last read a card (see {@link CardRules#unread}). Written by {@code POST /api/cards/{id}/read} only; it
 * never touches the card row. Deleting the card deletes its marks.
 */
@Entity
@Table(name = "card_read", indexes = @Index(name = "ix_card_read_username", columnList = "username"))
public class CardReadEntity {

    @Embeddable
    public record Key(@Column(name = "card_id") Long cardId, @Column(nullable = false) String username)
            implements Serializable {
    }

    @EmbeddedId
    public Key id;

    @MapsId("cardId")
    @ManyToOne(optional = false)
    @JoinColumn(name = "card_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    public CardEntity card;

    @Column(name = "read_at", nullable = false)
    public Instant readAt;
}
