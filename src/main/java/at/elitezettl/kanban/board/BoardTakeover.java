package at.elitezettl.kanban.board;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

/**
 * Stores the default board ({@link DefaultBoard}) and every board with open cards at startup, if not stored yet. Boards whose cards are all
 * done had already vanished from every list before boards were stored and are not brought back. Idempotent; after the
 * first start it only keeps the default board in place on a fresh database.
 */
@ApplicationScoped
public class BoardTakeover {

    @Inject
    BoardRepository boards;

    @Inject
    DefaultBoard defaultBoard;

    @Inject
    EntityManager em;

    void onStart(@Observes StartupEvent event) {
        takeOver();
    }

    @Transactional
    public void takeOver() {
        boards.ensure(defaultBoard.name(), BoardRepository.SYSTEM);
        em.createQuery("select distinct c.board from CardEntity c where c.done = false", String.class)
                .getResultList()
                .forEach(name -> boards.ensure(name, BoardRepository.SYSTEM));
    }
}
