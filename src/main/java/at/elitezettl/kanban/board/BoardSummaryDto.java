package at.elitezettl.kanban.board;

/**
 * One entry of {@code GET /api/boards}: a stored board, its open cards, how many of them are assigned to the caller,
 * and whether it can be deleted (no open cards, not the default board).
 */
public record BoardSummaryDto(String name, long openCardCount, long myOpenCardCount, boolean deletable) {
}
