package at.elitezettl.kanban.season;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.AdminGate;
import at.elitezettl.kanban.live.BoardChanged;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * The only place that decides which season a day has, and the store of the seasons' extra dates.
 */
@ApplicationScoped
public class SeasonService {

    /** Most extra dates one season may have. */
    public static final int MAX_EXTRA_DATES = 100;

    @Inject
    SeasonDateRepository dates;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    @Inject
    Event<BoardChanged> boardChanged;

    @Inject
    AdminGate adminGate;

    /** Today in the board's time zone. */
    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    /**
     * The season of {@code day}: the season it is an extra date of, else the first season in priority order whose
     * calendar window contains it, else none.
     */
    @Transactional
    public Optional<Season> current(LocalDate day) {
        return dates.findByIdOptional(day)
                .flatMap(extra -> Season.byId(extra.season))
                .or(() -> Arrays.stream(Season.values())
                        .filter(season -> season.windowContaining(day).isPresent())
                        .findFirst());
    }

    /** Id of today's season, {@code null} when there is none. */
    @Transactional
    public String currentId() {
        return current(today()).map(Season::id).orElse(null);
    }

    /** Every season in priority order with its next window and extra dates, plus today's season. */
    @Transactional
    public SeasonsDto list() {
        LocalDate today = today();
        Map<String, List<LocalDate>> extra = dates.allByDate().stream().collect(Collectors.groupingBy(
                row -> row.season, Collectors.mapping(row -> row.date, Collectors.toList())));
        List<SeasonDto> seasons = Arrays.stream(Season.values())
                .map(season -> dto(season, today, extra.getOrDefault(season.id(), List.of())))
                .toList();
        return new SeasonsDto(current(today).map(Season::id).orElse(null), seasons);
    }

    /**
     * Replaces the extra dates of one season with {@code values} (ISO dates, duplicates removed) and pushes a snapshot
     * when that changes today's season. Only administrators may do it.
     *
     * @throws ApiException 403 for a caller who is not an administrator, 404 for an unknown season, 400 for a value that is not an ISO date or more than
     *                      {@value #MAX_EXTRA_DATES} dates, 409 when a date is an extra date of another season
     */
    @Transactional
    public SeasonDto setExtraDates(String id, List<String> values) {
        adminGate.require();
        Season season = Season.byId(id).orElseThrow(() -> ApiException.notFound("Season " + id
                + " does not exist. Seasons: " + Arrays.stream(Season.values()).map(Season::id)
                        .collect(Collectors.joining(", ")) + "."));
        Set<LocalDate> wanted = parse(values);
        dates.takenByOthers(season, wanted).stream().findFirst().ifPresent(taken -> {
            String other = Season.byId(taken.season).map(Season::label).orElse(taken.season);
            throw ApiException.conflict(taken.date + " is already an extra date of " + other + " ("
                    + taken.season + "). Remove it there first.");
        });

        LocalDate today = today();
        Optional<Season> before = current(today);
        List<SeasonDateEntity> existing = dates.ofSeason(season);
        existing.stream().filter(row -> !wanted.contains(row.date)).forEach(dates::delete);
        Set<LocalDate> kept = existing.stream().map(row -> row.date).collect(Collectors.toSet());
        wanted.stream().filter(date -> !kept.contains(date)).forEach(date -> {
            SeasonDateEntity row = new SeasonDateEntity();
            row.date = date;
            row.season = season.id();
            dates.persist(row);
        });
        dates.flush();
        if (!Objects.equals(before, current(today))) {
            boardChanged.fire(new BoardChanged("season dates changed"));
        }
        return dto(season, today, List.copyOf(wanted));
    }

    private static Set<LocalDate> parse(List<String> values) {
        if (values == null) {
            throw ApiException.badRequest("dates", "must be an array of ISO dates (YYYY-MM-DD)");
        }
        Set<LocalDate> result = new TreeSet<>();
        for (String value : values) {
            try {
                result.add(LocalDate.parse(Objects.requireNonNull(value).trim()));
            } catch (DateTimeParseException | NullPointerException e) {
                throw ApiException.badRequest("dates", "'" + value + "' is not an ISO date (YYYY-MM-DD)");
            }
        }
        if (result.size() > MAX_EXTRA_DATES) {
            throw ApiException.badRequest("dates", "at most " + MAX_EXTRA_DATES + " dates per season");
        }
        return result;
    }

    private static SeasonDto dto(Season season, LocalDate today, List<LocalDate> extraDates) {
        return new SeasonDto(season.id(), season.label(), season.nextWindow(today), extraDates);
    }
}
