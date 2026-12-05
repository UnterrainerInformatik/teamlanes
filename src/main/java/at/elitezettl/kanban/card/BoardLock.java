package at.elitezettl.kanban.card;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

/**
 * Serialises all writes that change positions.
 */
@ApplicationScoped
public class BoardLock {

    @Inject
    EntityManager em;

    @Transactional
    void createRow(@Observes StartupEvent event) {
        if (em.find(BoardLockEntity.class, BoardLockEntity.ID) == null) {
            BoardLockEntity row = new BoardLockEntity();
            row.id = BoardLockEntity.ID;
            em.persist(row);
        }
    }

    /** Locks the board until the current transaction ends. */
    @Transactional(Transactional.TxType.MANDATORY)
    public void acquire() {
        em.find(BoardLockEntity.class, BoardLockEntity.ID, LockModeType.PESSIMISTIC_WRITE);
    }
}
