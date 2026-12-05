package at.elitezettl.kanban.season;

import java.time.LocalDate;
import java.util.List;

/**
 * One season as listed by {@code GET /api/seasons}.
 *
 * @param id         kebab-case id, such as {@code new-year}
 * @param label      German name
 * @param nextWindow the calendar window that contains today, or else the next one
 * @param extraDates the extra dates, ascending
 */
public record SeasonDto(String id, String label, SeasonWindow nextWindow, List<LocalDate> extraDates) {
}
