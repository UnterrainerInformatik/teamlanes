package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.CardRules.Checklist;
import at.elitezettl.kanban.common.ApiException;

/**
 * The pure rules for due date, overdue, priority and checklist counts, without a running application.
 */
class CardRulesTest {

    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final LocalDate CREATED = LocalDate.parse("2026-11-20");

    @Test
    void defaultDeadlineIsSevenDaysOn() {
        assertThat(CardRules.defaultDueDate(CREATED)).isEqualTo(date("2026-11-27"));
    }

    @Test
    void overdueFromTheDayAfterTheDueDate() {
        CardEntity card = openCard(date("2026-11-20"));

        assertThat(CardRules.isOverdue(card, date("2026-11-19"))).isFalse();
        assertThat(CardRules.isOverdue(card, date("2026-11-20"))).isFalse();
        assertThat(CardRules.isOverdue(card, date("2026-11-21"))).isTrue();
        assertThat(CardRules.dueInDays(card.dueDate, date("2026-11-21"))).isEqualTo(-1);
    }

    @Test
    void parkedCardIsNeverOverdue() {
        CardEntity card = openCard(null);
        card.createdAt = Instant.parse("2026-09-21T08:00:00Z");
        card.priority = CardPriority.PARKED;

        assertThat(CardRules.ageDays(card.createdAt, CREATED, VIENNA)).isEqualTo(60);
        assertThat(CardRules.isOverdue(card, CREATED)).isFalse();
    }

    @Test
    void doneCardIsNeverOverdue() {
        CardEntity card = openCard(date("2026-11-10"));
        card.done = true;

        assertThat(CardRules.isOverdue(card, CREATED)).isFalse();
    }

    @Test
    void ageCountsCalendarDaysInTheBoardTimeZone() {
        assertThat(CardRules.ageDays(Instant.parse("2026-11-19T16:00:00Z"), date("2026-11-20"), VIENNA)).isEqualTo(1);
    }

    @Test
    void creationDateIsTakenInTheBoardTimeZone() {
        assertThat(CardRules.createdDate(Instant.parse("2026-11-19T23:30:00Z"), VIENNA)).isEqualTo(CREATED);
    }

    @Test
    void parkedCardTakesNoDueDate() {
        CardRules.checkParked(null);
        assertThatThrownBy(() -> CardRules.checkParked(CREATED)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.fields()).containsKey("dueDate"));
    }

    @Test
    void removedThresholdNamesItsField() {
        assertThat(CardRules.staleAfterDaysRemoved().fields()).containsKey("staleAfterDays");
    }

    @Test
    void priorityIsNormalHighOrParked() {
        assertThat(CardRules.validPriority(null)).isEqualTo(CardPriority.NORMAL);
        assertThat(CardRules.validPriority("normal")).isEqualTo(CardPriority.NORMAL);
        assertThat(CardRules.validPriority("high")).isEqualTo(CardPriority.HIGH);
        assertThat(CardRules.validPriority("parked")).isEqualTo(CardPriority.PARKED);
        assertThatThrownBy(() -> CardRules.validPriority("urgent")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.fields()).containsKey("priority"));
    }

    @Test
    void mixedChecklistIsCounted() {
        assertThat(CardRules.checklist(
                "Rechner Sabrina\n- [x] Rechner holen\n- [ ] Neu aufsetzen\n- [ ] An Luki übergeben"))
                .isEqualTo(new Checklist(3, 1));
    }

    @Test
    void plainListIsNoChecklist() {
        assertThat(CardRules.checklist("Drucker tauschen\n- Toner\n- Papier")).isEqualTo(new Checklist(0, 0));
    }

    @Test
    void markersIndentAndCapitalX() {
        assertThat(CardRules.checklist("Hardware\n  * [X] Monitor\n+ [ ] Maus\n- [ ]\n-[ ] Tastatur"))
                .isEqualTo(new Checklist(3, 1));
        assertThat(CardRules.checklist("\t- [x] Kabel")).isEqualTo(new Checklist(1, 1));
    }

    @Test
    void checkboxNeedsASpaceOrTheLineEndAfterIt() {
        assertThat(CardRules.checklist("- [x]Kabel\n- [y] Kabel\n[ ] Kabel")).isEqualTo(new Checklist(0, 0));
    }

    @Test
    void windowsLineEndsAreHandled() {
        assertThat(CardRules.checklist("Umzug\r\n- [x] Packen\r\n- [ ]\r\n- [X] Tragen"))
                .isEqualTo(new Checklist(3, 2));
    }

    @Test
    void checkboxInsideACodeBlockIsNotCounted() {
        assertThat(CardRules.checklist("Vorlage\n- [ ] echt\n```\n- [ ] Beispiel\n```\n"))
                .isEqualTo(new Checklist(1, 0));
        assertThat(CardRules.checklist("Vorlage\n```bash \n- [x] a\n```\n- [x] b\n```\n- [ ] c"))
                .isEqualTo(new Checklist(2, 1));
    }

    @Test
    void checkboxAfterAnUnclosedFenceIsCounted() {
        assertThat(CardRules.checklist("Vorlage\n```\n- [x] erledigt")).isEqualTo(new Checklist(1, 1));
    }

    @Test
    void titleIsNeverAFence() {
        assertThat(CardRules.checklist("\n```\n- [ ] a\n```\n- [ ] b")).isEqualTo(new Checklist(2, 0));
    }

    private static CardEntity openCard(LocalDate dueDate) {
        CardEntity card = new CardEntity();
        card.createdAt = Instant.parse("2026-11-13T08:00:00Z");
        card.dueDate = dueDate;
        return card;
    }

    private static LocalDate date(String value) {
        return LocalDate.parse(value);
    }
}
