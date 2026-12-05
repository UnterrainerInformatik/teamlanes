package at.elitezettl.kanban.notification;

import java.time.Duration;

import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Hands a mail to the SMTP server and waits for the answer, at most {@link #TIMEOUT}. A separate bean, so tests can
 * make sending fail.
 */
@ApplicationScoped
public class MailTransport {

    static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Inject
    ReactiveMailer mailer;

    /** @throws RuntimeException when the SMTP server refused the mail, could not be reached or did not answer in time */
    public void send(Mail mail) {
        mailer.send(mail).await().atMost(TIMEOUT);
    }
}
