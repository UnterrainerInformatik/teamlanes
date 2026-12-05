package at.elitezettl.kanban.season;

import java.util.List;

/**
 * Answer of {@code GET /api/seasons}.
 *
 * @param current id of today's season, {@code null} when there is none
 * @param seasons every season in priority order
 */
public record SeasonsDto(String current, List<SeasonDto> seasons) {
}
