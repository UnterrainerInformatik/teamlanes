package at.elitezettl.kanban.support;

import at.elitezettl.kanban.notification.MailTransport;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;

/**
 * The real transport (into the mock mailbox in tests), or a refusing SMTP server while {@link #setFailing} is on.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class FlakyMailTransport extends MailTransport {

    @Inject
    MockMailbox mailbox;

    private volatile boolean failing;

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    /** Working again, with an empty mailbox. */
    public void reset() {
        failing = false;
        mailbox.clear();
    }

    @Override
    public void send(Mail mail) {
        if (failing) {
            throw new IllegalStateException("Connection refused: smtp.test.invalid");
        }
        super.send(mail);
    }
}
