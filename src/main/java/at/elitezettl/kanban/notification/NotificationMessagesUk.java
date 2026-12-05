package at.elitezettl.kanban.notification;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.Message;

/**
 * The texts of a notification mail in Ukrainian. The subject follows the Ukrainian plural (one: 1, 21, 31 …; few:
 * 2–4, 22–24 …; many: the rest, 11–14 included). The kind phrases are passive ("… користувачем Lena") so that neither
 * the verb nor the name has to agree with the actor's gender.
 */
@Localized("uk")
public interface NotificationMessagesUk extends NotificationMessages {

    @Override
    @Message("TeamLanes: {#if count.mod(10) == 1 && count.mod(100) != 11}{count} картку змінено"
            + "{#else if count.mod(10) >= 2 && count.mod(10) <= 4 && (count.mod(100) < 12 || count.mod(100) > 14)}"
            + "{count} картки змінено{#else}{count} карток змінено{/if}")
    String subject(int count);

    @Override
    @Message("Інші змінили ваші картки:")
    String intro();

    @Override
    @Message("Дошка")
    String boardLabel();

    @Override
    @Message("Відкрито")
    String openLane();

    @Override
    @Message("Відкрити дошку")
    String openBoard();

    @Override
    @Message("призначено вам користувачем {actor}")
    String assigned(String actor);

    @Override
    @Message("передано в «{target}» користувачем {actor}")
    String unassigned(String target, String actor);

    @Override
    @Message("текст змінено користувачем {actor}")
    String text(String actor);

    @Override
    @Message("термін змінено користувачем {actor}")
    String due(String actor);

    @Override
    @Message("пріоритет змінено користувачем {actor}")
    String priority(String actor);

    @Override
    @Message("завершено користувачем {actor}")
    String done(String actor);

    @Override
    @Message("знову відкрито користувачем {actor}")
    String reopened(String actor);

    @Override
    @Message("видалено користувачем {actor}")
    String deleted(String actor);

    @Override
    @Message("Термін")
    String dueLabel();

    @Override
    @Message("без терміну")
    String noDue();

    @Override
    @Message("Пріоритет")
    String priorityLabel();

    @Override
    @Message("звичайний")
    String priorityNormal();

    @Override
    @Message("високий")
    String priorityHigh();

    @Override
    @Message("відкладено")
    String priorityParked();

    @Override
    @Message("позначено")
    String ticked();

    @Override
    @Message("позначку знято")
    String unticked();

    @Override
    @Message("Зрештою без змін: зміни скасовано.")
    String unchangedInTheEnd();

    @Override
    @Message("Скорочено. Повна картка є на дошці.")
    String shortened();

    @Override
    @Message("Ви отримуєте ці листи, бо хтось інший змінив ваші картки. Вимкнути їх можна в меню користувача на дошці: Листи про зміни.")
    String footer();

    @Override
    @Message("TeamLanes: тестовий лист від {host}")
    String testMailSubject(String host);

    @Override
    @Message("Це тестовий лист від {sender}, надісланий з дошки {url}, щоб перевірити поштовий сервер. Нічого робити не потрібно.")
    String testMailText(String sender, String url);
}
