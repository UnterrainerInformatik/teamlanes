package at.elitezettl.kanban.language;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DefaultLanguageTest {

    @Test
    void supportedValues() {
        assertThat(DefaultLanguage.resolve("de")).isEqualTo(Language.DE);
        assertThat(DefaultLanguage.resolve("fr")).isEqualTo(Language.FR);
        assertThat(DefaultLanguage.resolve("uk")).isEqualTo(Language.UK);
    }

    @Test
    void languageTagCountsByItsPrimarySubtag() {
        assertThat(DefaultLanguage.resolve("de-AT")).isEqualTo(Language.DE);
        assertThat(DefaultLanguage.resolve("EN")).isEqualTo(Language.EN);
    }

    @Test
    void unknownOrEmptyValueIsGerman() {
        assertThat(DefaultLanguage.resolve("pt")).isEqualTo(Language.DE);
        assertThat(DefaultLanguage.resolve("")).isEqualTo(Language.DE);
        assertThat(DefaultLanguage.resolve(null)).isEqualTo(Language.DE);
    }
}
