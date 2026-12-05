package at.elitezettl.kanban.card;

import java.util.List;

/**
 * One page of done cards, newest finished first, and the number of done cards matching the filters regardless of
 * paging.
 */
public record DoneCardsDto(List<CardDto> cards, long total) {
}
