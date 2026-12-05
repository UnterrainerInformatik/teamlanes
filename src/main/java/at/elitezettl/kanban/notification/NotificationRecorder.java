package at.elitezettl.kanban.notification;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.jboss.logging.Logger;

import at.elitezettl.kanban.board.BoardAccessRepository;
import at.elitezettl.kanban.board.BoardMembers;
import at.elitezettl.kanban.card.CardNotice;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/**
 * Turns committed card changes into pending notifications, one row per person and kind. Nobody is notified of their
 * own change, and only a person with an active lane, an e-mail address and the switch on is notified; nothing is
 * recorded when the installation sends no mail. A card of a protected board is mailed only to holders of its role.
 */
@ApplicationScoped
public class NotificationRecorder {

    private static final Logger LOG = Logger.getLogger(NotificationRecorder.class);

    @Inject
    MailSettings settings;

    @Inject
    LaneRepository lanes;

    @Inject
    NotificationSettingRepository switches;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    BoardAccessRepository boardAccess;

    @Inject
    BoardMembers boardMembers;

    @Inject
    Clock clock;

    void onNotice(@Observes(during = TransactionPhase.AFTER_SUCCESS) CardNotice notice) {
        if (!settings.available() || notice.actor() == null) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> record(notice));
        } catch (RuntimeException e) {
            LOG.warnf(e, "Could not record the notification for card %d.", notice.cardId());
        }
    }

    private void record(CardNotice notice) {
        String role = boardAccess.findByIdOptional(notice.board()).map(access -> access.role).orElse(null);
        for (CardNotice.Entry entry : notice.entries()) {
            if (entry.recipient().equals(notice.actor()) || !wantsMail(entry.recipient())
                    || role != null && !boardMembers.holds(role, entry.recipient())) {
                continue;
            }
            NotificationPendingEntity row = new NotificationPendingEntity();
            row.recipient = entry.recipient();
            row.cardId = notice.cardId();
            row.kind = entry.kind();
            row.actor = notice.actor();
            row.actorName = notice.actorName() == null ? notice.actor() : notice.actorName();
            row.targetName = entry.targetName();
            row.board = notice.board();
            row.title = notice.title();
            row.textBefore = notice.textBefore();
            row.textAfter = notice.textAfter();
            row.dueBefore = notice.dueBefore();
            row.dueAfter = notice.dueAfter();
            row.priorityBefore = notice.priorityBefore();
            row.priorityAfter = notice.priorityAfter();
            row.createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
            pending.persist(row);
        }
    }

    private boolean wantsMail(String username) {
        LaneEntity lane = lanes.findByUsername(username).orElse(null);
        return lane != null && lane.active && lane.mergedInto == null && lane.email != null && !lane.email.isBlank()
                && switches.enabled(username);
    }
}
