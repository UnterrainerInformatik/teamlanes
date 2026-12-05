package at.elitezettl.kanban.notification;

import at.elitezettl.kanban.language.Language;
import io.quarkus.qute.i18n.Message;
import io.quarkus.qute.i18n.MessageBundle;

/**
 * The texts of a notification mail, in English; one sub-interface per further language of {@link Language}.
 */
@MessageBundle(value = "notificationMessages", locale = "en")
public interface NotificationMessages {

    /** Subject: product and number of cards. */
    @Message("TeamLanes: {#if count == 1}1 card changed{#else}{count} cards changed{/if}")
    String subject(int count);

    /** First line of the mail. */
    @Message("Other people changed cards of yours:")
    String intro();

    /** Label in front of the board name. */
    @Message("Board")
    String boardLabel();

    /** Name of lane {@code Offen}, the target of a card given away to nobody. */
    @Message("Open")
    String openLane();

    /** Text of the link to the board. */
    @Message("Open the board")
    String openBoard();

    @Message("assigned to you by {actor}")
    String assigned(String actor);

    @Message("given to {target} by {actor}")
    String unassigned(String target, String actor);

    @Message("text changed by {actor}")
    String text(String actor);

    @Message("due date changed by {actor}")
    String due(String actor);

    @Message("priority changed by {actor}")
    String priority(String actor);

    @Message("finished by {actor}")
    String done(String actor);

    @Message("reopened by {actor}")
    String reopened(String actor);

    @Message("deleted by {actor}")
    String deleted(String actor);

    /** Last sentence: why the mail came and where to switch the mails off. */
    @Message("You get these mails because someone else changed cards of yours. You can switch them off in the user menu of the board: E-mail on changes.")
    String footer();

    /** Subject of the test mail an administrator sends (POST /api/admin/test-mail): product and host of the board. */
    @Message("TeamLanes: test mail from {host}")
    String testMailSubject(String host);

    /** Text of the test mail: who sent it from which board. */
    @Message("This is a test mail. {sender} sent it from the board at {url} to check the mail server. No action is needed.")
    String testMailText(String sender, String url);
}
