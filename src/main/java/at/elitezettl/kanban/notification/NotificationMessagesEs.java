package at.elitezettl.kanban.notification;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.Message;

/**
 * The texts of a notification mail in Spanish.
 */
@Localized("es")
public interface NotificationMessagesEs extends NotificationMessages {

    @Override
    @Message("TeamLanes: {#if count == 1}1 tarjeta modificada{#else}{count} tarjetas modificadas{/if}")
    String subject(int count);

    @Override
    @Message("Otras personas han modificado tus tarjetas:")
    String intro();

    @Override
    @Message("Tablero")
    String boardLabel();

    @Override
    @Message("Abierto")
    String openLane();

    @Override
    @Message("Abrir el tablero")
    String openBoard();

    @Override
    @Message("asignada por {actor}")
    String assigned(String actor);

    @Override
    @Message("dada a {target} por {actor}")
    String unassigned(String target, String actor);

    @Override
    @Message("texto modificado por {actor}")
    String text(String actor);

    @Override
    @Message("fecha límite modificada por {actor}")
    String due(String actor);

    @Override
    @Message("prioridad modificada por {actor}")
    String priority(String actor);

    @Override
    @Message("terminada por {actor}")
    String done(String actor);

    @Override
    @Message("reabierta por {actor}")
    String reopened(String actor);

    @Override
    @Message("eliminada por {actor}")
    String deleted(String actor);

    @Override
    @Message("Vence")
    String dueLabel();

    @Override
    @Message("sin fecha")
    String noDue();

    @Override
    @Message("Prioridad")
    String priorityLabel();

    @Override
    @Message("normal")
    String priorityNormal();

    @Override
    @Message("alta")
    String priorityHigh();

    @Override
    @Message("aparcada")
    String priorityParked();

    @Override
    @Message("marcada")
    String ticked();

    @Override
    @Message("desmarcada")
    String unticked();

    @Override
    @Message("Sin cambios al final: los cambios se deshicieron.")
    String unchangedInTheEnd();

    @Override
    @Message("Acortado. La tarjeta completa está en el tablero.")
    String shortened();

    @Override
    @Message("Recibes estos correos porque otra persona ha modificado tus tarjetas. Puedes desactivarlos en el menú de usuario del tablero: Correo al haber cambios.")
    String footer();

    @Override
    @Message("TeamLanes: correo de prueba de {host}")
    String testMailSubject(String host);

    @Override
    @Message("Este es un correo de prueba. {sender} lo envió desde el tablero {url} para comprobar el servidor de correo. No hace falta hacer nada.")
    String testMailText(String sender, String url);
}
