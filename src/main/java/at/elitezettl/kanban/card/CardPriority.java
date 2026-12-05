package at.elitezettl.kanban.card;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Priority of a card. Each lane holds three blocks from top to bottom: high, normal, parked. A parked card lies
 * around without a deadline. Stored as the constant name, sent as JSON in lower case.
 */
public enum CardPriority {
    NORMAL,
    HIGH,
    PARKED;

    @JsonValue
    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Place of this priority's block in a lane, counted from the top. */
    public int block() {
        return switch (this) {
            case HIGH -> 0;
            case NORMAL -> 1;
            case PARKED -> 2;
        };
    }
}
