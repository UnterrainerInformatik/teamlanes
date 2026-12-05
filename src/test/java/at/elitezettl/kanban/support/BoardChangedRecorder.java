package at.elitezettl.kanban.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import at.elitezettl.kanban.live.BoardChanged;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;

/**
 * Records every {@link BoardChanged} that reached the after-commit phase, the phase the broadcaster listens in.
 */
@ApplicationScoped
public class BoardChangedRecorder {

    private final List<BoardChanged> committed = new CopyOnWriteArrayList<>();

    void onChange(@Observes(during = TransactionPhase.AFTER_SUCCESS) BoardChanged event) {
        committed.add(event);
    }

    public List<BoardChanged> committed() {
        return List.copyOf(committed);
    }

    public void clear() {
        committed.clear();
    }
}
