package at.elitezettl.kanban.personal;

import at.elitezettl.kanban.language.Language;
import java.util.List;
import java.util.Map;

/**
 * The names of the three lanes a personal board starts with, in the language of the request: the first supported
 * language of {@code Accept-Language}, else the installation's default language.
 */
public final class DefaultLaneNames {

    private static final Map<Language, List<String>> NAMES = Map.of(
            Language.EN, List.of("Inbox", "In progress", "Waiting"),
            Language.DE, List.of("Eingang", "In Arbeit", "Wartet"),
            Language.FR, List.of("Boîte de réception", "En cours", "En attente"),
            Language.IT, List.of("In arrivo", "In corso", "In attesa"),
            Language.ES, List.of("Bandeja de entrada", "En curso", "En espera"),
            Language.UK, List.of("Вхідні", "В роботі", "Очікує"));

    private DefaultLaneNames() {
    }

    /**
     * @param acceptLanguage the request's {@code Accept-Language} header, or {@code null}
     * @param fallback       the language when the header names none of the supported ones
     * @return the three default lane names, inbox first
     */
    public static List<String> of(String acceptLanguage, Language fallback) {
        return NAMES.get(Language.fromAcceptLanguage(acceptLanguage).orElse(fallback));
    }
}
