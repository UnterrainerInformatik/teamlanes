package at.elitezettl.kanban.lane;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import at.elitezettl.kanban.board.BoardAccess;
import at.elitezettl.kanban.common.ApiException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

/**
 * Lane order, the lane list for clients and the lookup of assignees.
 */
@ApplicationScoped
public class LaneService {

    /** Person lanes ordered by display name, case-insensitively; the id keeps equal names stable. */
    public static final Comparator<LaneEntity> LANE_ORDER = Comparator
            .comparing(LaneEntity::displayName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(lane -> lane.id);

    /** Number of busiest person lanes that get a {@code quickPickRank}. */
    public static final int QUICK_PICK_LIMIT = 6;

    @Inject
    LaneRepository lanes;

    @Inject
    EntityManager em;

    @Inject
    BoardAccess boardAccess;

    /**
     * {@code Offen}, every active person lane (also empty ones) and inactive lanes that still hold open cards, in
     * lane order. Lanes merged into a main lane are left out. The {@value #QUICK_PICK_LIMIT} active person lanes with
     * the most open cards get a {@code quickPickRank}, ties in lane order. Counts and ranks leave out the cards of
     * protected boards the caller may not see.
     */
    @Transactional
    public List<LaneDto> list() {
        Map<Long, Long> counts = openCardCounts();
        List<LaneEntity> listed = lanes.listAll().stream()
                .filter(lane -> lane.mergedInto == null)
                .filter(lane -> lane.active || counts.getOrDefault(lane.id, 0L) > 0)
                .sorted(LANE_ORDER)
                .toList();
        Map<Long, Integer> ranks = new HashMap<>();
        listed.stream()
                .filter(lane -> lane.active && counts.getOrDefault(lane.id, 0L) > 0)
                .sorted(Comparator.comparing((LaneEntity lane) -> counts.get(lane.id)).reversed()
                        .thenComparing(LANE_ORDER))
                .limit(QUICK_PICK_LIMIT)
                .forEach(lane -> ranks.put(lane.id, ranks.size() + 1));
        List<LaneDto> result = new ArrayList<>();
        result.add(LaneDto.open(counts.getOrDefault(null, 0L)));
        listed.forEach(lane -> result.add(LaneDto.of(lane, counts.getOrDefault(lane.id, 0L), ranks.get(lane.id))));
        return result;
    }

    /**
     * Number of open cards per lane id that the caller may see; key {@code null} is {@code Offen}.
     */
    public Map<Long, Long> openCardCounts() {
        Set<String> hidden = boardAccess.caller().hidden();
        Map<Long, Long> counts = new HashMap<>();
        TypedQuery<Object[]> query = em.createQuery("select l.id, count(c) from CardEntity c left join c.lane l "
                + "where c.done = false" + (hidden.isEmpty() ? "" : " and c.board not in :hidden") + " group by l.id",
                Object[].class);
        if (!hidden.isEmpty()) {
            query.setParameter("hidden", hidden);
        }
        query.getResultList().forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    /**
     * Resolves an assignee for a new card or a move.
     *
     * @param username user name of an active person lane, or {@code null} for {@code Offen}; a secondary account
     *                 resolves to its main lane
     * @param field    request field to name in the error
     * @return the lane, or {@code null} for {@code Offen}
     * @throws ApiException 400 when no active lane has that user name
     */
    public LaneEntity resolveAssignee(String username, String field) {
        if (username == null) {
            return null;
        }
        LaneEntity lane = lanes.findByUsername(username)
                .orElseThrow(() -> ApiException.badRequest(field,
                        "No lane has the user name '" + username + "'; use a username from GET /api/lanes."))
                .mainLane();
        if (!lane.active) {
            throw ApiException.badRequest(field, "The lane of '" + username + "' is inactive and takes no new cards.");
        }
        return lane;
    }
}
