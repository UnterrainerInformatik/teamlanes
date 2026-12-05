package at.elitezettl.kanban.lane;

/**
 * Fired synchronously inside the sync's transaction when a lane starts being merged into a main lane, so the cards
 * of the secondary lane can follow.
 */
public record LaneMerged(LaneEntity secondary, LaneEntity main) {
}
