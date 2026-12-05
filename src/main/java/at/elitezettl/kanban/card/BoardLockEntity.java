package at.elitezettl.kanban.card;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The single row every position-changing write locks first ({@code SELECT ... FOR UPDATE}), so concurrent writes are
 * serialised and positions stay dense. One lock for the whole board, which also covers {@code Offen}.
 */
@Entity
@Table(name = "board_lock")
public class BoardLockEntity {

    public static final long ID = 1L;

    @Id
    public Long id;
}
