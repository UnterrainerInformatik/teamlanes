package at.elitezettl.kanban.notification;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.Message;

/**
 * The texts of a notification mail in German.
 */
@Localized("de")
public interface NotificationMessagesDe extends NotificationMessages {

    @Override
    @Message("TeamLanes: {#if count == 1}1 Karte geändert{#else}{count} Karten geändert{/if}")
    String subject(int count);

    @Override
    @Message("Andere haben Karten von dir geändert:")
    String intro();

    @Override
    @Message("Board")
    String boardLabel();

    @Override
    @Message("Offen")
    String openLane();

    @Override
    @Message("Board öffnen")
    String openBoard();

    @Override
    @Message("zugewiesen von {actor}")
    String assigned(String actor);

    @Override
    @Message("an {target} gegeben von {actor}")
    String unassigned(String target, String actor);

    @Override
    @Message("Text geändert von {actor}")
    String text(String actor);

    @Override
    @Message("Fälligkeit geändert von {actor}")
    String due(String actor);

    @Override
    @Message("Priorität geändert von {actor}")
    String priority(String actor);

    @Override
    @Message("erledigt von {actor}")
    String done(String actor);

    @Override
    @Message("wieder geöffnet von {actor}")
    String reopened(String actor);

    @Override
    @Message("gelöscht von {actor}")
    String deleted(String actor);

    @Override
    @Message("Du bekommst diese Mails, weil jemand anderer Karten von dir geändert hat. Abschalten kannst du sie im Benutzermenü des Boards: E-Mail bei Änderungen.")
    String footer();

    @Override
    @Message("TeamLanes: Testmail von {host}")
    String testMailSubject(String host);

    @Override
    @Message("Das ist eine Testmail. {sender} hat sie vom Board {url} aus verschickt, um den Mailserver zu prüfen. Es ist nichts zu tun.")
    String testMailText(String sender, String url);
}
