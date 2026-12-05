package at.elitezettl.kanban.season;

import java.time.LocalDate;

/**
 * The days of one season in one year, first and last day included.
 *
 * @param from first day
 * @param to   last day
 */
public record SeasonWindow(LocalDate from, LocalDate to) {

    public boolean contains(LocalDate day) {
        return !day.isBefore(from) && !day.isAfter(to);
    }
}
