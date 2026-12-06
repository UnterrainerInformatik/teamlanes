package at.elitezettl.kanban.board;

import java.util.Set;
import java.util.regex.Pattern;

import at.elitezettl.kanban.common.ApiException;

/**
 * The rules for board names, in one place. A board is only a name on its cards: 1 to {@value #MAX_LENGTH} characters
 * of {@code a-z}, {@code 0-9} and {@code -}, starting with a letter or digit, and not one of the {@link #RESERVED}
 * paths of the app and the proxy.
 */
public final class BoardName {

    public static final int MAX_LENGTH = 32;

    /** Request field and query parameter that carries a board name; named in every error. */
    public static final String FIELD = "board";

    /** First path segments the app or the proxy uses itself; {@code me} is the personal board, {@code done} the done cards. */
    public static final Set<String> RESERVED = Set.of("api", "mcp", "q", "ai", "help", "assets", "boards", "me", "done");

    /** The rules in words, for error messages. */
    public static final String RULES = "a board name is 1 to " + MAX_LENGTH + " characters of lowercase letters a-z, "
            + "digits and '-', starting with a letter or digit, and not one of the reserved names "
            + String.join(", ", RESERVED.stream().sorted().toList()) + ".";

    private static final Pattern PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0," + (MAX_LENGTH - 1) + "}");

    private BoardName() {
    }

    public static boolean isValid(String name) {
        return name != null && PATTERN.matcher(name).matches() && !RESERVED.contains(name);
    }

    /**
     * @param name a board name from a request; {@code null} breaks the rules (see {@link DefaultBoard#orDefault} for
     *             requests where an absent board means the default board)
     * @return the name
     * @throws ApiException 400 naming {@value #FIELD} when the name breaks the rules
     */
    public static String valid(String name) {
        if (!isValid(name)) {
            throw ApiException.badRequest(FIELD, "board must be 1 to " + MAX_LENGTH + " characters of lowercase "
                    + "letters a-z, digits and '-', starting with a letter or digit, and not one of the reserved "
                    + "names " + String.join(", ", RESERVED.stream().sorted().toList()) + ".");
        }
        return name;
    }
}
