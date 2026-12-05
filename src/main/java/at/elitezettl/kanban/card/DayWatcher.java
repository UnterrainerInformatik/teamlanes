package at.elitezettl.kanban.card;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.season.SeasonService;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Pushes a snapshot when the local date changes, so the days until due move on and cards turn overdue without anybody
 * touching them. Both are computed on every read from the date alone, so the date change is the only moment they move.
 * The same goes for the season, which also switches on an empty board.
 */
@ApplicationScoped
public class DayWatcher {

    @Inject
    CardRepository cards;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    @Inject
    SeasonService seasons;

    /** Local date of the previous run; {@code null} before the first one. */
    private volatile LocalDate lastDate;

    @Inject
    Event<BoardChanged> boardChanged;

    @Scheduled(identity = "day-watch", every = "{kanban.day-watch.interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        check();
    }

    /**
     * Fires one {@link BoardChanged} if the local date changed since the previous run while there are open cards or
     * the new date has another season than the previous one. The first run only records the date.
     *
     * @return whether a snapshot was pushed
     */
    @Transactional
    public boolean check() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
        LocalDate previous = lastDate;
        lastDate = today;
        if (previous == null || previous.equals(today)) {
            return false;
        }
        if (cards.count("done = false") > 0
                || !Objects.equals(seasons.current(previous), seasons.current(today))) {
            boardChanged.fire(new BoardChanged("date changed"));
            return true;
        }
        return false;
    }
}
