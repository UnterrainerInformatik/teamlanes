package at.elitezettl.kanban.notification;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.Message;

/**
 * The texts of a notification mail in French.
 */
@Localized("fr")
public interface NotificationMessagesFr extends NotificationMessages {

    @Override
    @Message("TeamLanes : {#if count == 1}1 carte modifiée{#else}{count} cartes modifiées{/if}")
    String subject(int count);

    @Override
    @Message("D'autres personnes ont modifié vos cartes :")
    String intro();

    @Override
    @Message("Tableau")
    String boardLabel();

    @Override
    @Message("Ouvert")
    String openLane();

    @Override
    @Message("Ouvrir le tableau")
    String openBoard();

    @Override
    @Message("attribuée par {actor}")
    String assigned(String actor);

    @Override
    @Message("donnée à {target} par {actor}")
    String unassigned(String target, String actor);

    @Override
    @Message("texte modifié par {actor}")
    String text(String actor);

    @Override
    @Message("date d'échéance modifiée par {actor}")
    String due(String actor);

    @Override
    @Message("priorité modifiée par {actor}")
    String priority(String actor);

    @Override
    @Message("terminée par {actor}")
    String done(String actor);

    @Override
    @Message("rouverte par {actor}")
    String reopened(String actor);

    @Override
    @Message("supprimée par {actor}")
    String deleted(String actor);

    @Override
    @Message("Échéance")
    String dueLabel();

    @Override
    @Message("pas d'échéance")
    String noDue();

    @Override
    @Message("Priorité")
    String priorityLabel();

    @Override
    @Message("normale")
    String priorityNormal();

    @Override
    @Message("haute")
    String priorityHigh();

    @Override
    @Message("en attente")
    String priorityParked();

    @Override
    @Message("cochée")
    String ticked();

    @Override
    @Message("décochée")
    String unticked();

    @Override
    @Message("Inchangée au final : les modifications ont été annulées.")
    String unchangedInTheEnd();

    @Override
    @Message("Raccourci. La carte complète est sur le tableau.")
    String shortened();

    @Override
    @Message("Vous recevez ces e-mails parce que quelqu'un d'autre a modifié vos cartes. Vous pouvez les désactiver dans le menu utilisateur du tableau : E-mail en cas de modification.")
    String footer();

    @Override
    @Message("TeamLanes : e-mail de test de {host}")
    String testMailSubject(String host);

    @Override
    @Message("Ceci est un e-mail de test. {sender} l'a envoyé depuis le tableau {url} pour vérifier le serveur de messagerie. Aucune action n'est requise.")
    String testMailText(String sender, String url);
}
