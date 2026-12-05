package at.elitezettl.kanban.board;

import at.elitezettl.kanban.common.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The role that protects a board. A board without a row is public. Kept apart from {@link BoardEntity} on purpose:
 * deleting a board leaves this row, so the board's done cards stay protected and the board is protected again when it
 * is stored again.
 */
@Entity
@Table(name = "board_access")
public class BoardAccessEntity extends AuditedEntity {

    @Id
    @Column(length = BoardName.MAX_LENGTH)
    public String board;

    /** A client role of {@code kanban.role-client}, see {@link BoardRole}. */
    @Column(nullable = false, length = BoardRole.MAX_LENGTH)
    public String role;
}
