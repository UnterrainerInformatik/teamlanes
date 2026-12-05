package at.elitezettl.kanban.board;

import java.util.List;

import at.elitezettl.kanban.card.CardDto;
import at.elitezettl.kanban.lane.LaneKind;

/**
 * One lane of a board view with all its open cards: the cards of the board first, then those of other boards, each
 * part in lane order. {@code openCardCount} counts only the board's own cards when the view has {@code focus}.
 */
public record BoardLaneDto(LaneKind kind, String username, String firstName, String lastName, String displayName,
        String email, boolean active, Integer colorIndex, long openCardCount, List<CardDto> cards) {
}
