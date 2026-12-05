package at.elitezettl.kanban.card;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import at.elitezettl.kanban.lane.LaneEntity;

/**
 * Validated filters of a done-card query; every {@code null} means "any".
 *
 * @param board       board name
 * @param hidden      boards whose cards never match: the protected boards the caller may not see
 * @param createdBy   user name of the creator
 * @param openLane    only cards finished in {@code Offen}
 * @param lane        only cards finished in this main lane or one of its secondary lanes; ignored with
 *                    {@code openLane}
 * @param noMatch     an assignee was asked for that has no lane, so nothing matches
 * @param words       lowercase words that must all occur in the text; empty for no full-text filter
 * @param doneFrom    first instant included
 * @param doneBefore  first instant no longer included
 */
record DoneCardFilter(String board, Set<String> hidden, String createdBy, boolean openLane, LaneEntity lane, boolean noMatch,
        List<String> words, Instant doneFrom, Instant doneBefore) {
}
