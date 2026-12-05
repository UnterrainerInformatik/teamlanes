package at.elitezettl.kanban.lane;

/**
 * A lane as listed by {@code GET /api/lanes}.
 */
public record LaneDto(LaneKind kind, String username, String firstName, String lastName, String displayName,
        String email, boolean active, Integer colorIndex, long openCardCount,
        Integer quickPickRank) {

    public static final String OPEN_DISPLAY_NAME = "Offen";

    public static LaneDto open(long openCardCount) {
        return new LaneDto(LaneKind.OPEN, null, null, null, OPEN_DISPLAY_NAME, null, true, null, openCardCount, null);
    }

    public static LaneDto of(LaneEntity lane, long openCardCount, Integer quickPickRank) {
        return new LaneDto(LaneKind.PERSON, lane.username, lane.firstName, lane.lastName, lane.displayName(),
                lane.email, lane.active, lane.colorIndex, openCardCount, quickPickRank);
    }
}
