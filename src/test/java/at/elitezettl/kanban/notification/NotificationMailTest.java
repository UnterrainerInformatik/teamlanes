package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.CardPriority;
import at.elitezettl.kanban.card.NoticeKind;
import at.elitezettl.kanban.language.Language;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/**
 * The mail for the scenario "Lena assigns {@code Lidl Kassa tauschen} on board {@code cms} to Georg", per language,
 * and the card content with its change marks.
 */
@QuarkusTest
class NotificationMailTest {

    private static final LocalDate DEC_12 = LocalDate.of(2026, 12, 12);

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

    @Test
    void wholeCardWithoutChangeMarks() {
        String text = "Lidl Kassa tauschen\nAnsprechpartner: Hr. Maier\n- [ ] Gerät bestellen";
        NotificationPendingEntity row = withContent(assigned(), text, text, DEC_12, DEC_12, CardPriority.HIGH,
                CardPriority.HIGH);

        NotificationMail.Rendered rendered = mail.render(List.of(row), Language.DE);

        assertThat(rendered.text()).contains("zugewiesen von Lena Gruber", "\n  Ansprechpartner: Hr. Maier\n",
                "\n  - [ ] Gerät bestellen\n", "Fällig: 12.12.2026\n", "Priorität: hoch\n")
                .doesNotContain("  Lidl Kassa tauschen", "+ ", "→");
        assertThat(rendered.html()).contains("Ansprechpartner: Hr. Maier", "&#9744;&nbsp;Gerät bestellen",
                "Fällig: 12.12.2026", "Priorität: hoch").doesNotContain("line-through", "#dafbe1");
    }

    @Test
    void parkedCard() {
        NotificationPendingEntity row = withContent(assigned(), "Lidl Kassa tauschen", "Lidl Kassa tauschen", null,
                null, CardPriority.PARKED, CardPriority.PARKED);

        assertThat(mail.render(List.of(row), Language.DE).text()).contains("Fällig: kein Termin",
                "Priorität: geparkt");
    }

    @Test
    void deletedCardShowsItsLastText() {
        String text = "Lidl Kassa tauschen\nFiliale Wels";
        NotificationPendingEntity row = withContent(row(1, NoticeKind.DELETED, "Lena Gruber", "Lidl Kassa tauschen"),
                text, text, DEC_12, DEC_12, CardPriority.NORMAL, CardPriority.NORMAL);

        assertThat(mail.render(List.of(row), Language.DE).text()).contains("gelöscht von Lena Gruber",
                "  Filiale Wels").doesNotContain("+ ", "- Filiale");
    }

    @Test
    void lineAdded() {
        NotificationMail.Rendered rendered = render(textChange("Lidl Kassa tauschen\nFiliale Wels",
                "Lidl Kassa tauschen\nSeriennummer: 4711\nFiliale Wels"));

        assertThat(rendered.text()).contains("\n+ Seriennummer: 4711\n  Filiale Wels\n")
                .doesNotContain("  Lidl Kassa tauschen");
        assertThat(rendered.html()).contains("#dafbe1; border-left: 3px solid #1a7f37;\">Seriennummer: 4711</div>")
                .doesNotContain("line-through");
    }

    @Test
    void lineChanged() {
        NotificationMail.Rendered rendered = render(textChange("Kassa\nAnsprechpartner: Hr. Maier\nWels",
                "Kassa\nAnsprechpartner: Fr. Huber\nWels"));

        assertThat(rendered.text()).contains("\n- Ansprechpartner: Hr. Maier\n+ Ansprechpartner: Fr. Huber\n");
        assertThat(rendered.html()).containsSubsequence("line-through", "Ansprechpartner: Hr. Maier", "#dafbe1",
                "Ansprechpartner: Fr. Huber");
    }

    @Test
    void checkboxTicked() {
        NotificationMail.Rendered rendered = render(textChange("Kassa\n- [ ] Gerät bestellen",
                "Kassa\n- [x] Gerät bestellen"));

        assertThat(rendered.text()).contains("+ - [x] Gerät bestellen (abgehakt)")
                .doesNotContain("- - [ ] Gerät bestellen");
        assertThat(rendered.html()).contains("&#9745;", "Gerät bestellen", "abgehakt").doesNotContain("&#9744;",
                "line-through");
    }

    @Test
    void dueDateMoved() {
        NotificationPendingEntity row = withContent(row(1, NoticeKind.DUE, "Lena Gruber", "Kassa"), "Kassa", "Kassa",
                DEC_12, LocalDate.of(2026, 12, 19), CardPriority.NORMAL, CardPriority.NORMAL);

        NotificationMail.Rendered rendered = mail.render(List.of(row), Language.DE);

        assertThat(rendered.text()).contains("Fällig: 12.12.2026 → 19.12.2026", "Priorität: normal\n");
        assertThat(rendered.html()).contains("<s style=\"color: #59636e;\">12.12.2026</s>",
                "font-weight: bold;\">19.12.2026</span>");
    }

    @Test
    void severalEditsAreComparedWithTheFirstState() {
        String first = "Kassa\nZeile 2\nZeile 3";
        String second = "Kassa\nZeile 2 neu\nZeile 3";
        String third = "Kassa\nZeile 2 neu\nZeile 3 neu";
        NotificationPendingEntity lena = withContent(row(1, NoticeKind.TEXT, "Lena Gruber", "Kassa"), first, second,
                DEC_12, DEC_12, CardPriority.NORMAL, CardPriority.NORMAL);
        NotificationPendingEntity sina = withContent(row(1, NoticeKind.TEXT, "Sina Muster", "Kassa"), second, third,
                DEC_12, DEC_12, CardPriority.NORMAL, CardPriority.NORMAL);

        String text = mail.render(List.of(lena, sina), Language.DE).text();

        assertThat(text).contains("Text geändert von Lena Gruber, Sina Muster",
                "- Zeile 2\n- Zeile 3\n+ Zeile 2 neu\n+ Zeile 3 neu\n");
    }

    @Test
    void changedBack() {
        NotificationPendingEntity up = withContent(row(1, NoticeKind.PRIORITY, "Lena Gruber", "Kassa"), "Kassa",
                "Kassa", DEC_12, DEC_12, CardPriority.NORMAL, CardPriority.HIGH);
        NotificationPendingEntity down = withContent(row(1, NoticeKind.PRIORITY, "Lena Gruber", "Kassa"), "Kassa",
                "Kassa", DEC_12, DEC_12, CardPriority.HIGH, CardPriority.NORMAL);

        NotificationMail.Rendered rendered = mail.render(List.of(up, down), Language.DE);

        assertThat(rendered.text()).contains("Am Ende unverändert", "Priorität: normal\n").doesNotContain("→");
        assertThat(rendered.html()).contains("Am Ende unverändert").doesNotContain("<s ");
    }

    @Test
    void markdownInTheHtmlPart() {
        String text = "Kassa\n**Dringend:** ==🔴Server== neu starten";
        NotificationMail.Rendered rendered = render(withContent(assigned(), text, text, DEC_12, DEC_12,
                CardPriority.NORMAL, CardPriority.NORMAL));

        assertThat(rendered.html()).contains("<b>Dringend:</b> <span style=\"background-color: #ffb8b8;\">Server</span>");
        assertThat(rendered.text()).contains("  **Dringend:** ==🔴Server== neu starten");
    }

    @Test
    void htmlInACardText() {
        String text = "Kassa\n<img src=\"https://example.com/x.png\">";
        NotificationMail.Rendered rendered = render(withContent(assigned(), text, text, DEC_12, DEC_12,
                CardPriority.NORMAL, CardPriority.NORMAL));

        assertThat(rendered.html()).contains("&lt;img src=&quot;https://example.com/x.png&quot;&gt;")
                .doesNotContain("<img");
    }

    @Test
    void longCardIsShortenedAroundTheChange() {
        String before = IntStream.rangeClosed(1, 120).mapToObj(i -> "Zeile " + i).collect(Collectors.joining("\n"));
        String after = before.replace("Zeile 50\n", "Zeile 50 neu\n");

        NotificationMail.Rendered rendered = render(textChange(before, after));

        assertThat(rendered.text()).contains("  …\n  Zeile 48\n  Zeile 49\n- Zeile 50\n+ Zeile 50 neu\n  Zeile 51\n"
                + "  Zeile 52\n  …\n", "Gekürzt. Die ganze Karte steht am Board.")
                .doesNotContain("Zeile 47\n", "Zeile 53\n");
        assertThat(rendered.html()).contains("Gekürzt.").doesNotContain("Zeile 47<", "Zeile 53<");
    }

    @Test
    void longCardWithoutChangeShowsItsBeginning() {
        String text = IntStream.rangeClosed(1, 120).mapToObj(i -> "Zeile " + i).collect(Collectors.joining("\n"));

        String rendered = render(withContent(assigned(), text, text, DEC_12, DEC_12, CardPriority.NORMAL,
                CardPriority.NORMAL)).text();

        assertThat(rendered).contains("  Zeile 2\n", "  Zeile 21\n", "Gekürzt.").doesNotContain("Zeile 22\n");
    }

    @Test
    void changedTitleIsShownInTheBody() {
        String text = render(textChange("Kassa alt\nWels", "Kassa neu\nWels")).text();

        assertThat(text).contains("- Kassa alt\n+ Kassa neu\n  Wels\n");
    }

    @Test
    void codeBlockIsNotRendered() {
        String text = "Drucker\n```\n- [ ] kein Punkt\n```";
        String html = render(withContent(assigned(), text, text, DEC_12, DEC_12, CardPriority.NORMAL,
                CardPriority.NORMAL)).html();

        assertThat(html).contains("monospace", "- [ ] kein Punkt").doesNotContain("&#9744;");
    }

    @Test
    void rowWithoutSnapshotsShowsTheTitleOnly() {
        NotificationMail.Rendered rendered = render(assigned());

        assertThat(rendered.text()).doesNotContain("Fällig", "Priorität");
        assertThat(rendered.html()).doesNotContain("Fällig");
    }

    private NotificationMail.Rendered render(NotificationPendingEntity row) {
        return mail.render(List.of(row), Language.DE);
    }

    private static NotificationPendingEntity textChange(String before, String after) {
        return withContent(row(1, NoticeKind.TEXT, "Lena Gruber", "Kassa"), before, after, DEC_12, DEC_12,
                CardPriority.NORMAL, CardPriority.NORMAL);
    }

    private static NotificationPendingEntity withContent(NotificationPendingEntity row, String textBefore,
            String textAfter, LocalDate dueBefore, LocalDate dueAfter, CardPriority priorityBefore,
            CardPriority priorityAfter) {
        row.textBefore = textBefore;
        row.textAfter = textAfter;
        row.dueBefore = dueBefore;
        row.dueAfter = dueAfter;
        row.priorityBefore = priorityBefore;
        row.priorityAfter = priorityAfter;
        return row;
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
