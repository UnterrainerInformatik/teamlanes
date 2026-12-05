package at.elitezettl.kanban.card;

/**
 * A user marked a card as read; only that user's view of the board changed. Fired inside the transaction, observed
 * with {@code TransactionPhase.AFTER_SUCCESS} like {@link at.elitezettl.kanban.live.BoardChanged}.
 *
 * @param username the reader, main account for a secondary account
 */
public record ReadMarked(String username) {
}
