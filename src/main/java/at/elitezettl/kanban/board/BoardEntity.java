package at.elitezettl.kanban.board;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A stored board. Cards name their board in {@code card.board} without a foreign key, so done cards of a deleted board
 * stay untouched; this table is the list of boards, which keeps a board while it has no open cards.
 */
@Entity
@Table(name = "board")
public class BoardEntity {

    @Id
    @Column(length = BoardName.MAX_LENGTH)
    public String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt;

    /** {@code system} for the take-over at startup, {@code null} for an anonymous caller in open mode. */
    @Column(name = "created_by", updatable = false)
    public String createdBy;
}
