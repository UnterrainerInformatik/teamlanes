package at.elitezettl.kanban.season;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Arrays;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The festive looks of the board, in priority order: when calendar windows overlap, the first season wins. Each window
 * repeats every year; extra dates are data ({@link SeasonDateEntity}). Sent and stored as its kebab-case id.
 */
public enum Season {
    VALENTINE("valentine", "Valentinstag") {
        @Override
        public SeasonWindow window(int year) {
            return fixed(year, MonthDay.of(2, 14), MonthDay.of(2, 14));
        }
    },
    CARNIVAL("carnival", "Fasching") {
        /** Thursday before Ash Wednesday through Shrove Tuesday. */
        @Override
        public SeasonWindow window(int year) {
            LocalDate easter = EasterDate.of(year);
            return new SeasonWindow(easter.minusDays(52), easter.minusDays(47));
        }
    },
    EASTER("easter", "Ostern") {
        /** Palm Sunday through Easter Monday. */
        @Override
        public SeasonWindow window(int year) {
            LocalDate easter = EasterDate.of(year);
            return new SeasonWindow(easter.minusDays(7), easter.plusDays(1));
        }
    },
    HALLOWEEN("halloween", "Halloween") {
        @Override
        public SeasonWindow window(int year) {
            return fixed(year, MonthDay.of(10, 25), MonthDay.of(10, 31));
        }
    },
    CHRISTMAS("christmas", "Weihnachten") {
        @Override
        public SeasonWindow window(int year) {
            return fixed(year, MonthDay.of(12, 1), MonthDay.of(12, 27));
        }
    },
    NEW_YEAR("new-year", "Neujahr") {
        /** 28 December of {@code year} through 6 January of the following year. */
        @Override
        public SeasonWindow window(int year) {
            return new SeasonWindow(LocalDate.of(year, 12, 28), LocalDate.of(year + 1, 1, 6));
        }
    };

    private final String id;
    private final String label;

    Season(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** The window that starts in {@code year}. */
    public abstract SeasonWindow window(int year);

    @JsonValue
    public String id() {
        return id;
    }

    /** German name shown to users. */
    public String label() {
        return label;
    }

    /** The window that contains {@code day}, if any; a window may have started the year before. */
    public Optional<SeasonWindow> windowContaining(LocalDate day) {
        return Optional.of(window(day.getYear() - 1)).filter(w -> w.contains(day))
                .or(() -> Optional.of(window(day.getYear())).filter(w -> w.contains(day)));
    }

    /** The window that contains {@code today}, or else the earliest one starting after it. */
    public SeasonWindow nextWindow(LocalDate today) {
        return windowContaining(today).orElseGet(() -> {
            SeasonWindow thisYear = window(today.getYear());
            return thisYear.from().isAfter(today) ? thisYear : window(today.getYear() + 1);
        });
    }

    /** The season with this id, if any. */
    public static Optional<Season> byId(String id) {
        return Arrays.stream(values()).filter(season -> season.id.equals(id)).findFirst();
    }

    private static SeasonWindow fixed(int year, MonthDay from, MonthDay to) {
        return new SeasonWindow(from.atYear(year), to.atYear(year));
    }
}
