package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.NoticeKind;
import at.elitezettl.kanban.language.Language;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/**
 * The mail for the scenario "Lena assigns {@code Lidl Kassa tauschen} on board {@code cms} to Georg", per language.
 */
@QuarkusTest
class NotificationMailTest {

    @Inject
    NotificationMail mail;

    @Test
    void german() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.DE);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 1 Karte geändert");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Board: cms", "zugewiesen von Lena Gruber",
                "https://kanban.elite-zettl.at/cms", "Benutzermenü", "E-Mail bei Änderungen");
        assertThat(rendered.html()).contains("<html lang=\"de\">", "Lidl Kassa tauschen",
                "zugewiesen von Lena Gruber", "href=\"https://kanban.elite-zettl.at/cms\"", "Board öffnen");
    }

    @Test
    void english() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.EN);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 1 card changed");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Board: cms", "assigned to you by Lena Gruber",
                "https://kanban.elite-zettl.at/cms", "user menu");
    }

    @Test
    void french() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.FR);

        assertThat(rendered.subject()).isEqualTo("TeamLanes : 1 carte modifiée");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Tableau: cms",
                "attribuée par Lena Gruber", "https://kanban.elite-zettl.at/cms");
    }

    @Test
    void italian() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.IT);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 1 scheda modificata");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Bacheca: cms", "assegnata da Lena Gruber",
                "https://kanban.elite-zettl.at/cms");
    }

    @Test
    void spanish() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.ES);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 1 tarjeta modificada");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Tablero: cms", "asignada por Lena Gruber",
                "https://kanban.elite-zettl.at/cms");
    }

    @Test
    void ukrainian() {
        NotificationMail.Rendered rendered = mail.render(List.of(assigned()), Language.UK);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 1 картку змінено");
        assertThat(rendered.text()).contains("Lidl Kassa tauschen", "Дошка: cms",
                "призначено вам користувачем Lena Gruber", "https://kanban.elite-zettl.at/cms", "Листи про зміни");
        assertThat(rendered.html()).contains("<html lang=\"uk\">", "Відкрити дошку");
    }

    @Test
    void ukrainianSubjectFollowsThePlural() {
        assertThat(subjectFor(Language.UK, 3)).isEqualTo("TeamLanes: 3 картки змінено");
        assertThat(subjectFor(Language.UK, 5)).isEqualTo("TeamLanes: 5 карток змінено");
        assertThat(subjectFor(Language.UK, 11)).isEqualTo("TeamLanes: 11 карток змінено");
        assertThat(subjectFor(Language.UK, 12)).isEqualTo("TeamLanes: 12 карток змінено");
        assertThat(subjectFor(Language.UK, 21)).isEqualTo("TeamLanes: 21 картку змінено");
        assertThat(subjectFor(Language.UK, 22)).isEqualTo("TeamLanes: 22 картки змінено");
    }

    @Test
    void severalChangesOfOneCardAreOneEntry() {
        NotificationPendingEntity text = row(1, NoticeKind.TEXT, "Lena Gruber", "Lidl Kassa tauschen");
        NotificationPendingEntity text2 = row(1, NoticeKind.TEXT, "Sina Muster", "Lidl Kassa tauschen");
        NotificationPendingEntity due = row(1, NoticeKind.DUE, "Lena Gruber", "Lidl Kassa tauschen Wels");
        NotificationPendingEntity away = row(2, NoticeKind.UNASSIGNED, "Lena Gruber", "Hofer Drucker");

        NotificationMail.Rendered rendered = mail.render(List.of(text, text2, due, away), Language.DE);

        assertThat(rendered.subject()).isEqualTo("TeamLanes: 2 Karten geändert");
        assertThat(rendered.text())
                .contains("Lidl Kassa tauschen Wels\n", "- Text geändert von Lena Gruber, Sina Muster\n",
                        "- Fälligkeit geändert von Lena Gruber\n", "- an Offen gegeben von Lena Gruber\n")
                .doesNotContain("Lidl Kassa tauschen\n");
    }

    @Test
    void htmlEscapesCardTitles() {
        NotificationPendingEntity row = row(1, NoticeKind.TEXT, "Lena Gruber", "<b>Kassa</b> & Drucker");

        assertThat(mail.render(List.of(row), Language.EN).html())
                .contains("&lt;b&gt;Kassa&lt;/b&gt; &amp; Drucker").doesNotContain("<b>Kassa");
    }

    /** The subject of a mail about {@code count} different cards. */
    private String subjectFor(Language language, int count) {
        List<NotificationPendingEntity> rows = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            rows.add(row(i, NoticeKind.TEXT, "Lena Gruber", "Karte " + i));
        }
        return mail.render(rows, language).subject();
    }

    private static NotificationPendingEntity assigned() {
        return row(1, NoticeKind.ASSIGNED, "Lena Gruber", "Lidl Kassa tauschen");
    }

    private static NotificationPendingEntity row(long cardId, NoticeKind kind, String actorName, String title) {
        NotificationPendingEntity row = new NotificationPendingEntity();
        row.recipient = "georg.huber@cms-building.at";
        row.cardId = cardId;
        row.kind = kind;
        row.actor = actorName;
        row.actorName = actorName;
        row.board = "cms";
        row.title = title;
        row.createdAt = Instant.now();
        return row;
    }
}
