package at.elitezettl.kanban.notification;

import java.net.URI;

import at.elitezettl.kanban.common.ApiException;
import io.quarkus.mailer.Mail;
import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.MessageBundles;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Sends one test mail through the SMTP server of the notification mails and reports the server's answer. Nothing is
 * recorded as a notification.
 */
@ApplicationScoped
public class TestMail {

    @Inject
    MailSettings settings;

    @Inject
    MailTransport transport;

    /**
     * Sends the test mail to {@code to} on behalf of {@code sender}, in the installation's default language, and waits
     * for the mail server's answer.
     *
     * @throws ApiException 409 when mail is not available, 502 when the mail server refused the mail, could not be
     *                      reached or did not answer in time
     */
    public void send(String to, String sender) {
        String reason = settings.unavailableReason();
        if (reason != null) {
            throw ApiException.conflict(reason);
        }
        NotificationMessages messages = MessageBundles.get(NotificationMessages.class,
                Localized.Literal.of(settings.defaultLanguage().tag()));
        String url = settings.publicUrl();
        Mail mail = Mail.withText(to, messages.testMailSubject(host(url)), messages.testMailText(sender, url));
        try {
            transport.send(mail);
        } catch (RuntimeException e) {
            throw ApiException.badGateway("The mail server did not accept the test mail: " + rootMessage(e));
        }
    }

    private static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? url : host;
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return message == null || message.isBlank() ? root.getClass().getSimpleName() : message.strip();
    }
}
