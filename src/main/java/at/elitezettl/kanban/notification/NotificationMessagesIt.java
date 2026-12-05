package at.elitezettl.kanban.notification;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.Message;

/**
 * The texts of a notification mail in Italian.
 */
@Localized("it")
public interface NotificationMessagesIt extends NotificationMessages {

    @Override
    @Message("TeamLanes: {#if count == 1}1 scheda modificata{#else}{count} schede modificate{/if}")
    String subject(int count);

    @Override
    @Message("Altre persone hanno modificato le tue schede:")
    String intro();

    @Override
    @Message("Bacheca")
    String boardLabel();

    @Override
    @Message("Aperto")
    String openLane();

    @Override
    @Message("Apri la bacheca")
    String openBoard();

    @Override
    @Message("assegnata da {actor}")
    String assigned(String actor);

    @Override
    @Message("data a {target} da {actor}")
    String unassigned(String target, String actor);

    @Override
    @Message("testo modificato da {actor}")
    String text(String actor);

    @Override
    @Message("scadenza modificata da {actor}")
    String due(String actor);

    @Override
    @Message("priorità modificata da {actor}")
    String priority(String actor);

    @Override
    @Message("completata da {actor}")
    String done(String actor);

    @Override
    @Message("riaperta da {actor}")
    String reopened(String actor);

    @Override
    @Message("eliminata da {actor}")
    String deleted(String actor);

    @Override
    @Message("Scadenza")
    String dueLabel();

    @Override
    @Message("nessuna scadenza")
    String noDue();

    @Override
    @Message("Priorità")
    String priorityLabel();

    @Override
    @Message("normale")
    String priorityNormal();

    @Override
    @Message("alta")
    String priorityHigh();

    @Override
    @Message("in attesa")
    String priorityParked();

    @Override
    @Message("spuntata")
    String ticked();

    @Override
    @Message("spunta tolta")
    String unticked();

    @Override
    @Message("Alla fine invariata: le modifiche sono state annullate.")
    String unchangedInTheEnd();

    @Override
    @Message("Accorciato. La scheda completa è sulla bacheca.")
    String shortened();

    @Override
    @Message("Ricevi queste e-mail perché qualcun altro ha modificato le tue schede. Puoi disattivarle nel menu utente della bacheca: E-mail per le modifiche.")
    String footer();

    @Override
    @Message("TeamLanes: e-mail di prova da {host}")
    String testMailSubject(String host);

    @Override
    @Message("Questa è un'e-mail di prova. {sender} l'ha inviata dalla bacheca {url} per controllare il server di posta. Non serve fare nulla.")
    String testMailText(String sender, String url);
}
