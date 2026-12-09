package at.elitezettl.kanban.personal;

import java.time.Instant;
import java.util.List;

/**
 * A person's personal board: every lane in position order, each with the person's open cards placed there, limited to
 * {@code board} when a filter is given. {@code boards} names every board with open cards of the person (for a board
 * filter, independent of it); {@code colorIndex} is the colour of the person's team lane. {@code season} is the id of
 * today's season or {@code null}, as on the board view.
 */
public record PersonalBoardDto(String username, String board, List<String> boards, Integer colorIndex,
        List<PersonalLaneDto> lanes, String season, Instant generatedAt) {
}
