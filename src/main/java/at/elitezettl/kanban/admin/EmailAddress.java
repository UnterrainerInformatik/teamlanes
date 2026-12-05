package at.elitezettl.kanban.admin;

import java.util.regex.Pattern;

/**
 * A strict check for one bare e-mail address ({@code local@domain.tld}): no display name, no list, no white space.
 */
final class EmailAddress {

    /** Longest address SMTP allows. */
    static final int MAX_LENGTH = 254;

    private static final String PART = "[^\\s@<>(),;:\"\\[\\]\\\\]+";
    private static final Pattern ADDRESS = Pattern.compile(PART + "@" + PART + "\\." + PART);

    private EmailAddress() {
    }

    static boolean isValid(String value) {
        return value != null && value.length() <= MAX_LENGTH && ADDRESS.matcher(value).matches()
                && !value.contains("..");
    }
}
