package at.elitezettl.kanban.live;

/**
 * A person's personal board changed (lanes or placements). Fired inside the transaction, observed with
 * {@code TransactionPhase.AFTER_SUCCESS} like {@link BoardChanged}.
 *
 * @param owner user name of the person's main account
 */
public record PersonalBoardChanged(String owner) {
}
