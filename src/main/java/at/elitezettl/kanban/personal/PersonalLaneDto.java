package at.elitezettl.kanban.personal;

import java.util.List;

import at.elitezettl.kanban.card.CardDto;

/** One lane of a personal board with its cards in personal order; position 0 is the inbox. */
public record PersonalLaneDto(long id, String name, int position, List<CardDto> cards) {
}
