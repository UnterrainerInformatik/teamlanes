package at.elitezettl.kanban.language;

import java.util.Locale;
import java.util.Optional;

/**
 * The languages of the installation: of the web client's interface, of the installation's default language and of
 * notification mails.
 */
public enum Language {
    EN, DE, FR, IT, ES, UK;

    /** The lower-case language tag, as stored and as used for the message bundles. */
    public String tag() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The language of a tag such as {@code de} or {@code de-AT}, case ignored; empty for any other value. */
    public static Optional<Language> parse(String tag) {
        if (tag == null) {
            return Optional.empty();
        }
        String primary = tag.strip().split("[-_]", 2)[0].toLowerCase(Locale.ROOT);
        for (Language language : values()) {
            if (language.tag().equals(primary)) {
                return Optional.of(language);
            }
        }
        return Optional.empty();
    }

    /**
     * The first supported language of an {@code Accept-Language} header, in the order the header gives (weights are
     * ignored: browsers and the web client list the preferred language first).
     */
    public static Optional<Language> fromAcceptLanguage(String header) {
        if (header == null) {
            return Optional.empty();
        }
        for (String part : header.split(",")) {
            Optional<Language> language = parse(part.split(";", 2)[0]);
            if (language.isPresent()) {
                return language;
            }
        }
        return Optional.empty();
    }
}
