package at.elitezettl.kanban.language;

import java.util.Optional;

import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * The default language of the installation ({@code kanban.default-language}, {@code KANBAN_DEFAULT_LANGUAGE}): the web
 * client's fallback when the browser names none of the supported languages, and the language of mails to people
 * whose language is not known yet.
 */
@ApplicationScoped
public class DefaultLanguage {

    private static final Logger LOG = Logger.getLogger(DefaultLanguage.class);

    /** Used when the setting is empty or names no supported language. */
    static final Language FALLBACK = Language.DE;

    /** The setting that the default language replaced; still set means a forgotten configuration. */
    static final String FORMER_MAIL_LANGUAGE = "kanban.mail.language";

    @ConfigProperty(name = "kanban.default-language", defaultValue = "de")
    String configured;

    /** The default language; German when the setting names none of the supported languages. */
    public Language get() {
        return resolve(configured);
    }

    static Language resolve(String value) {
        return Language.parse(value).orElse(FALLBACK);
    }

    void onStart(@Observes StartupEvent event) {
        if (Language.parse(configured).isEmpty()) {
            LOG.warnf("KANBAN_DEFAULT_LANGUAGE=%s is not one of en, de, fr, it, es, uk: using %s.", configured,
                    FALLBACK.tag());
        }
        Optional<String> former = ConfigProvider.getConfig().getOptionalValue(FORMER_MAIL_LANGUAGE, String.class);
        if (former.isPresent()) {
            LOG.warnf("KANBAN_MAIL_LANGUAGE is no longer read: set KANBAN_DEFAULT_LANGUAGE instead (now %s).",
                    get().tag());
        }
    }
}
