package at.elitezettl.kanban.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.language.Language;
import io.quarkus.mailer.Mail;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Sends the collected notifications, one mail per person, once no new notification for that person arrived for the
 * quiet period, or at the latest after the maximum delay after the oldest one. Rows are deleted only after the SMTP
 * server took the mail; a failed mail is tried again on the next run, and rows older than {@link #GIVE_UP_AFTER} are
 * dropped with a warning. Runs without a transaction around the SMTP call, so a slow mail server holds no locks.
 */
@ApplicationScoped
public class NotificationSender {

    private static final Logger LOG = Logger.getLogger(NotificationSender.class);

    static final Duration GIVE_UP_AFTER = Duration.ofHours(24);

    /** The pending rows of one person with the address and language of the mail. */
    private record Batch(String recipient, String email, Language language, List<NotificationPendingEntity> rows) {
    }

    @Inject
    MailSettings settings;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    NotificationSettingRepository switches;

    @Inject
    LaneRepository lanes;

    @Inject
    NotificationMail mails;

    @Inject
    MailTransport transport;

    @Inject
    Clock clock;

    @Scheduled(identity = "notification-send", every = "{kanban.notification.interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        run();
    }

    /**
     * One run: drops what is too old, then sends every person's mail that is due.
     *
     * @return the number of mails the SMTP server took
     */
    public int run() {
        if (!settings.available()) {
            return 0;
        }
        int sent = 0;
        for (Batch batch : QuarkusTransaction.requiringNew().call(this::dueBatches)) {
            NotificationMail.Rendered rendered = mails.render(batch.rows(), batch.language());
            try {
                transport.send(Mail.withText(batch.email(), rendered.subject(), rendered.text())
                        .setHtml(rendered.html()));
            } catch (RuntimeException e) {
                LOG.warnf("Notification mail to %s failed, trying again on the next run: %s", batch.email(),
                        e.getMessage());
                continue;
            }
            List<Long> ids = batch.rows().stream().map(row -> row.id).toList();
            QuarkusTransaction.requiringNew().run(() -> pending.delete("id in ?1", ids));
            sent++;
        }
        return sent;
    }

    /** Drops rows that are too old or whose person can no longer get mail, and returns the batches due now. */
    private List<Batch> dueBatches() {
        Instant now = clock.instant();
        Map<String, List<NotificationPendingEntity>> byRecipient = new LinkedHashMap<>();
        for (NotificationPendingEntity row : pending.allInOrder()) {
            if (row.createdAt.isBefore(now.minus(GIVE_UP_AFTER))) {
                LOG.warnf("Dropping a notification for %s about card %d after %s without a successful mail.",
                        row.recipient, row.cardId, GIVE_UP_AFTER);
                pending.delete(row);
            } else {
                byRecipient.computeIfAbsent(row.recipient, recipient -> new ArrayList<>()).add(row);
            }
        }
        List<Batch> due = new ArrayList<>();
        byRecipient.forEach((recipient, rows) -> {
            LaneEntity lane = lanes.findByUsername(recipient).orElse(null);
            if (lane == null || !lane.active || lane.email == null || lane.email.isBlank()
                    || !switches.enabled(recipient)) {
                pending.delete("recipient", recipient);
                return;
            }
            Instant oldest = rows.getFirst().createdAt;
            Instant newest = rows.getLast().createdAt;
            if (!newest.plus(settings.quiet()).isAfter(now) || !oldest.plus(settings.maxDelay()).isAfter(now)) {
                due.add(new Batch(recipient, lane.email, language(recipient), rows));
            }
        });
        return due;
    }

    private Language language(String recipient) {
        NotificationSettingEntity setting = switches.findById(recipient);
        return setting == null ? settings.defaultLanguage()
                : Language.parse(setting.language).orElse(settings.defaultLanguage());
    }
}
