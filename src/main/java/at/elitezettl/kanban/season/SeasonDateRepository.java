package at.elitezettl.kanban.season;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class SeasonDateRepository implements PanacheRepositoryBase<SeasonDateEntity, LocalDate> {

    /** Every extra date, ascending. */
    public List<SeasonDateEntity> allByDate() {
        return list("order by date");
    }

    /** The extra dates of one season, ascending. */
    public List<SeasonDateEntity> ofSeason(Season season) {
        return list("season = ?1 order by date", season.id());
    }

    /** Those of {@code dates} that are extra dates of a season other than {@code season}, ascending. */
    public List<SeasonDateEntity> takenByOthers(Season season, Collection<LocalDate> dates) {
        return dates.isEmpty() ? List.of()
                : list("season <> ?1 and date in ?2 order by date", season.id(), dates);
    }
}
