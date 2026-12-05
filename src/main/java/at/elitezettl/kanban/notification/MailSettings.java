package at.elitezettl.kanban.notification;

import java.time.Duration;
import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.language.DefaultLanguage;
import at.elitezettl.kanban.language.Language;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * Whether this installation sends notification mails, and the values the mails are built from. Mail is available only
 * with an SMTP host ({@code KANBAN_SMTP_HOST}) and in Keycloak mode; otherwise nothing is recorded or sent.
 */
@ApplicationScoped
public class MailSettings {

    private static final Logger LOG = Logger.getLogger(MailSettings.class);

    @ConfigProperty(name = "kanban.mail.smtp-host")
    Optional<String> smtpHost;

    @ConfigProperty(name = "quarkus.mailer.from")
    Optional<String> from;

    @ConfigProperty(name = "kanban.public-url")
    String publicUrl;

    @ConfigProperty(name = "kanban.notification.quiet", defaultValue = "PT5M")
    Duration quiet;

    @ConfigProperty(name = "kanban.notification.max-delay", defaultValue = "PT30M")
    Duration maxDelay;

    @Inject
    Access access;

    @Inject
    DefaultLanguage defaultLanguage;

    /** Whether notification mails are recorded and sent. */
    public boolean available() {
        return available(smtpHost.orElse(null), access.isOpen());
    }

    static boolean available(String smtpHost, boolean openMode) {
        return smtpHost != null && !smtpHost.isBlank() && !openMode;
    }

    /** Why mail is not available, as an API message, or {@code null} when it is. */
    public String unavailableReason() {
        if (access.isOpen()) {
            return "Mail is not available in open mode.";
        }
        return available() ? null : "Mail is not available: KANBAN_SMTP_HOST is not set.";
    }

    /** The sender address of the mails, or {@code null} when none is set. */
    public String from() {
        return from.filter(value -> !value.isBlank()).orElse(null);
    }

    /** The language of a mail to a person whose language is not known: the installation's default language. */
    public Language defaultLanguage() {
        return defaultLanguage.get();
    }

    /** Address of the web client without a trailing slash. */
    public String publicUrl() {
        return publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    public Duration quiet() {
        return quiet;
    }

    public Duration maxDelay() {
        return maxDelay;
    }

    void onStart(@Observes StartupEvent event) {
        if (available()) {
            LOG.infof("E-mail notifications on: SMTP host %s, links to %s.", smtpHost.orElseThrow(), publicUrl());
            if (from.isEmpty() || from.get().isBlank()) {
                LOG.warn("KANBAN_MAIL_FROM is not set: the SMTP server will most likely refuse the notification mails.");
            }
        } else if (smtpHost.isPresent() && !smtpHost.get().isBlank()) {
            LOG.info("E-mail notifications off: not available in open mode.");
        } else {
            LOG.info("E-mail notifications off: KANBAN_SMTP_HOST is not set.");
        }
    }
}
