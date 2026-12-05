package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.language.Language;

class MailSettingsTest {

    @Test
    void availableOnlyWithAHostInKeycloakMode() {
        assertThat(MailSettings.available("smtp.office365.com", false)).isTrue();
        assertThat(MailSettings.available("smtp.office365.com", true)).isFalse();
        assertThat(MailSettings.available(null, false)).isFalse();
        assertThat(MailSettings.available("  ", false)).isFalse();
    }

    @Test
    void languagesFromTagsAndAcceptLanguage() {
        assertThat(Language.parse("de-AT")).contains(Language.DE);
        assertThat(Language.parse("ES")).contains(Language.ES);
        assertThat(Language.parse("uk-UA")).contains(Language.UK);
        assertThat(Language.parse("pt")).isEmpty();
        assertThat(Language.fromAcceptLanguage("pt-BR,fr;q=0.8,en;q=0.5")).contains(Language.FR);
        assertThat(Language.fromAcceptLanguage("de")).contains(Language.DE);
        assertThat(Language.fromAcceptLanguage("uk-UA,uk;q=0.9,ru;q=0.8")).contains(Language.UK);
        assertThat(Language.fromAcceptLanguage("pt, nl")).isEmpty();
        assertThat(Language.fromAcceptLanguage(null)).isEmpty();
    }
}
