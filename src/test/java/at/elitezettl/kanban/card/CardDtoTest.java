package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/**
 * The card as the API returns it, without a running application.
 */
class CardDtoTest {

    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final LocalDate TODAY = LocalDate.parse("2026-11-20");

    @Test
    void parkedCardHasNoDueFields() {
        CardEntity card = card(CardPriority.PARKED);
        card.dueDate = null;

        CardDto dto = CardDto.of(card, TODAY, VIENNA, false, null);

        assertThat(dto.priority()).isEqualTo(CardPriority.PARKED);
        assertThat(dto.dueDate()).isNull();
        assertThat(dto.dueInDays()).isNull();
        assertThat(dto.overdue()).isFalse();
        assertThat(dto.ageDays()).isEqualTo(60);
    }

    @Test
    void normalCardKeepsItsDueFields() {
        CardEntity card = card(CardPriority.NORMAL);
        card.dueDate = LocalDate.parse("2026-11-23");

        CardDto dto = CardDto.of(card, TODAY, VIENNA, false, null);

        assertThat(dto.dueDate()).isEqualTo(LocalDate.parse("2026-11-23"));
        assertThat(dto.dueInDays()).isEqualTo(3);
        assertThat(dto.overdue()).isFalse();
    }

    @Test
    void cardPastItsDueDateIsOverdue() {
        CardEntity card = card(CardPriority.HIGH);
        card.dueDate = LocalDate.parse("2026-11-19");

        CardDto dto = CardDto.of(card, TODAY, VIENNA, false, null);

        assertThat(dto.dueInDays()).isEqualTo(-1);
        assertThat(dto.overdue()).isTrue();
    }

    @Test
    void checklistIsCountedFromTheText() {
        CardEntity card = card(CardPriority.NORMAL);
        card.setText("Rechner Sabrina\n- [x] Rechner holen\n- [ ] Neu aufsetzen");

        CardDto dto = CardDto.of(card, TODAY, VIENNA, false, null);

        assertThat(dto.checklistTotal()).isEqualTo(2);
        assertThat(dto.checklistDone()).isEqualTo(1);
    }

    @Test
    void cardWithoutChecklistReportsZero() {
        CardDto dto = CardDto.of(card(CardPriority.PARKED), TODAY, VIENNA, false, null);

        assertThat(dto.checklistTotal()).isZero();
        assertThat(dto.checklistDone()).isZero();
    }

    private static CardEntity card(CardPriority priority) {
        CardEntity card = new CardEntity();
        card.id = 1L;
        card.setText("Altes Notebook entsorgen");
        card.createdAt = Instant.parse("2026-09-21T08:00:00Z");
        card.priority = priority;
        return card;
    }
}
