package at.elitezettl.kanban.board;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * The default board of the installation ({@code kanban.default-board}, {@code KANBAN_DEFAULT_BOARD}): always stored,
 * never deletable, and the board of a card or a board view requested without a board. An empty setting counts as
 * {@value #FALLBACK}; an invalid name stops the start.
 */
@ApplicationScoped
public class DefaultBoard {

    /** Used when the setting is empty. */
    static final String FALLBACK = "cms";

    /** The environment variable that sets the default board; named in the start error. */
    static final String VARIABLE = "KANBAN_DEFAULT_BOARD";

    @ConfigProperty(name = "kanban.default-board", defaultValue = FALLBACK)
    String configured;

    public DefaultBoard() {
    }

    /** For unit tests: a default board read from {@code configured}. */
    DefaultBoard(String configured) {
        this.configured = configured;
    }

    /** The default board's name. */
    public String name() {
        return resolve(configured);
    }

    /**
     * @param requested a board name from a request, or {@code null} for the default board
     * @return the default board for {@code null}, otherwise the checked name
     * @throws at.elitezettl.kanban.common.ApiException 400 naming board when the name breaks the rules
     */
    public String orDefault(String requested) {
        return requested == null ? name() : BoardName.valid(requested);
    }

    /** Whether {@code board} is the default board. */
    public boolean is(String board) {
        return name().equals(board);
    }

    /**
     * @throws IllegalStateException when the setting is no valid board name
     */
    static String resolve(String value) {
        if (value == null || value.isBlank()) {
            return FALLBACK;
        }
        String name = value.strip();
        if (!BoardName.isValid(name)) {
            throw new IllegalStateException(VARIABLE + "=" + value + " is no valid board name: " + BoardName.RULES);
        }
        return name;
    }

    void onStart(@Observes StartupEvent event) {
        name();
    }
}
