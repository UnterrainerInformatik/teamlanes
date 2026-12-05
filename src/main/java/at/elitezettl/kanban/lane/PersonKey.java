package at.elitezettl.kanban.lane;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The parts of a realm account that decide whether two accounts belong to one person.
 */
final class PersonKey {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private PersonKey() {
    }

    /**
     * First and last name without case, accents and extra spaces, {@code ß} as {@code ss}; {@code null} when either
     * name is blank.
     */
    static String of(String firstName, String lastName) {
        String first = normalize(firstName);
        String last = normalize(lastName);
        return first.isEmpty() || last.isEmpty() ? null : first + " " + last;
    }

    /** The part after the last {@code @}, lower case; {@code null} when there is none. */
    static String domain(String email) {
        if (email == null) {
            return null;
        }
        int at = email.lastIndexOf('@');
        String domain = at < 0 ? "" : email.substring(at + 1).strip().toLowerCase(Locale.ROOT);
        return domain.isEmpty() ? null : domain;
    }

    private static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFD);
        String plain = COMBINING_MARKS.matcher(decomposed).replaceAll("").replace("ß", "ss").replace("ẞ", "ss");
        return WHITESPACE.matcher(plain.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }
}
