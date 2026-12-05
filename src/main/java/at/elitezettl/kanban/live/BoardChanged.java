package at.elitezettl.kanban.live;

/**
 * Something visible on the board changed. Fired inside the changing transaction; observers that send snapshots
 * listen with {@code TransactionPhase.AFTER_SUCCESS}, so a rolled-back change is never announced.
 *
 * @param reason short description for the log
 */
public record BoardChanged(String reason) {
}
