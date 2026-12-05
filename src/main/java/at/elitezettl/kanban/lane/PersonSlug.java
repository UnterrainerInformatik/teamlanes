package at.elitezettl.kanban.lane;

import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The user name of a person kept in the app (open mode), derived once from the display name: lower case, letters and
 * digits, words joined by {@code -}, German umlauts transliterated, other accents dropped. {@code Jürgen Weiß} becomes
 * {@code juergen-weiss}; a name without any letter or digit becomes {@value #FALLBACK}.
 */
public final class PersonSlug {

    static final String FALLBACK = "person";

    /** Longest slug before a number suffix. */
    static final int MAX_LENGTH = 64;

    private PersonSlug() {
    }

    public static String of(String displayName) {
        String lower = displayName.strip().toLowerCase(Locale.ROOT)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
        String slug = Normalizer.normalize(lower, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() > MAX_LENGTH) {
            slug = slug.substring(0, MAX_LENGTH).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? FALLBACK : slug;
    }

    /** {@link #of} with {@code -2}, {@code -3} … appended until {@code taken} no longer matches. */
    public static String unique(String displayName, Predicate<String> taken) {
        String base = of(displayName);
        String candidate = base;
        for (int suffix = 2; taken.test(candidate); suffix++) {
            candidate = base + "-" + suffix;
        }
        return candidate;
    }
}
