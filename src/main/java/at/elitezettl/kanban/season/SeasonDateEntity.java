package at.elitezettl.kanban.season;

import java.time.LocalDate;

import at.elitezettl.kanban.common.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An extra date of a season: on that local date of the board's time zone the season is shown whatever the calendar
 * says. The date is the primary key, so one date belongs to at most one season.
 */
@Entity
@Table(name = "season_date")
public class SeasonDateEntity extends AuditedEntity {

    @Id
    @Column(name = "date")
    public LocalDate date;

    /** {@link Season#id()} of the season. */
    @Column(nullable = false, length = 32)
    public String season;
}
