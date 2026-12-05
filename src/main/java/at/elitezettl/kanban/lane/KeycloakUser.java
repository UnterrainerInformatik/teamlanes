package at.elitezettl.kanban.lane;

/**
 * The fields of a realm user the lanes are built from.
 */
public record KeycloakUser(String id, String username, String firstName, String lastName, String email,
        boolean enabled) {
}
