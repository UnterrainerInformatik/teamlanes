package at.elitezettl.kanban.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import at.elitezettl.kanban.card.CardNotice;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;

/**
 * Records every {@link CardNotice} that reached the after-commit phase, the phase the notification recorder listens in.
 */
@ApplicationScoped
public class CardNoticeRecorder {

    private final List<CardNotice> committed = new CopyOnWriteArrayList<>();

    void onNotice(@Observes(during = TransactionPhase.AFTER_SUCCESS) CardNotice notice) {
        committed.add(notice);
    }

    public List<CardNotice> committed() {
        return List.copyOf(committed);
    }

    public void clear() {
        committed.clear();
    }
}
