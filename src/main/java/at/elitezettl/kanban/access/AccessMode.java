package at.elitezettl.kanban.access;

import java.util.Locale;

/**
 * How callers get in: {@code KEYCLOAK} with an access token of the realm, {@code OPEN} without any sign-in.
 */
public enum AccessMode {
    OPEN, KEYCLOAK;

    /** The value as written in {@code KANBAN_AUTH_MODE} and in {@code GET /api/access}. */
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }
}
