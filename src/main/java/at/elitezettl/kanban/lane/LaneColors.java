package at.elitezettl.kanban.lane;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Colours of the lanes, given once to every new lane by the lane sync (Keycloak mode) or {@link PeopleService} (open
 * mode). Runs inside the caller's transaction.
 */
@ApplicationScoped
public class LaneColors {

    @Inject
    LaneRepository lanes;

    /**
     * Gives every lane without colour one of the colours used by the fewest active lanes, one lane after the other in
     * lane order. Among those it takes the colour farthest from the lane's neighbours (the nearest coloured, active,
     * unmerged lane before and after it in lane order; the smaller of the two distances counts), the lowest index
     * among equals. Merged lanes count as inactive. A colour once given is never changed.
     */
    public int assign() {
        List<LaneEntity> ordered = lanes.listAll().stream().sorted(LaneService.LANE_ORDER).toList();
        int[] usage = new int[LaneSync.COLOR_COUNT];
        ordered.stream()
                .filter(lane -> countsForColours(lane) && lane.colorIndex != null)
                .forEach(lane -> usage[lane.colorIndex]++);
        int changes = 0;
        for (int position = 0; position < ordered.size(); position++) {
            LaneEntity lane = ordered.get(position);
            if (lane.colorIndex != null) {
                continue;
            }
            List<Integer> neighbours = new ArrayList<>(2);
            neighbourColour(ordered, position, -1).ifPresent(neighbours::add);
            neighbourColour(ordered, position, 1).ifPresent(neighbours::add);
            int least = Arrays.stream(usage).min().orElseThrow();
            int best = -1;
            double bestDistance = -1;
            for (int index = 0; index < LaneSync.COLOR_COUNT; index++) {
                if (usage[index] != least) {
                    continue;
                }
                int candidate = index;
                double distance = neighbours.stream()
                        .mapToDouble(neighbour -> LanePalette.distance(candidate, neighbour))
                        .min()
                        .orElse(0);
                if (distance > bestDistance) {
                    best = index;
                    bestDistance = distance;
                }
            }
            lane.colorIndex = best;
            if (countsForColours(lane)) {
                usage[best]++;
            }
            changes++;
        }
        return changes;
    }

    /** Colour of the nearest coloured, active, unmerged lane from {@code position} in direction {@code step}. */
    private static Optional<Integer> neighbourColour(List<LaneEntity> ordered, int position, int step) {
        for (int i = position + step; i >= 0 && i < ordered.size(); i += step) {
            LaneEntity lane = ordered.get(i);
            if (countsForColours(lane) && lane.colorIndex != null) {
                return Optional.of(lane.colorIndex);
            }
        }
        return Optional.empty();
    }

    private static boolean countsForColours(LaneEntity lane) {
        return lane.active && lane.mergedInto == null;
    }
}
