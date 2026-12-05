package at.elitezettl.kanban.board;

import java.util.regex.Pattern;

import at.elitezettl.kanban.common.ApiException;

/**
 * The rules for the name of a role that protects a board: a client role of {@code kanban.role-client}, 1 to
 * {@value #MAX_LENGTH} characters of {@code a-z}, {@code 0-9}, {@code -}, {@code _} and {@code .}.
 */
public final class BoardRole {

    public static final int MAX_LENGTH = 64;

    /** Request field that carries the role; named in every error about it. */
    public static final String FIELD = "role";

    private static final Pattern PATTERN = Pattern.compile("[a-z0-9._-]{1," + MAX_LENGTH + "}");

    private BoardRole() {
    }

    public static boolean isValid(String role) {
        return role != null && PATTERN.matcher(role).matches();
    }

    /**
     * @return the role
     * @throws ApiException 400 naming {@value #FIELD} when the name breaks the rules
     */
    public static String valid(String role) {
        if (!isValid(role)) {
            throw ApiException.badRequest(FIELD, "role must be 1 to " + MAX_LENGTH + " characters of lowercase "
                    + "letters a-z, digits, '-', '_' and '.': the name of a client role of cms-kanban in Keycloak.");
        }
        return role;
    }
}
