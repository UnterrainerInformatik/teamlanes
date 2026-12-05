package at.elitezettl.kanban.lane;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

class PersonSlugTest {

    @Test
    void wordsJoinedByDash() {
        assertThat(PersonSlug.of("Anna Berger")).isEqualTo("anna-berger");
    }

    @Test
    void umlautsTransliterated() {
        assertThat(PersonSlug.of("Jürgen Weiß")).isEqualTo("juergen-weiss");
        assertThat(PersonSlug.of("Örs Ägerter")).isEqualTo("oers-aegerter");
    }

    @Test
    void otherAccentsDropped() {
        assertThat(PersonSlug.of("Zoë Jiménez")).isEqualTo("zoe-jimenez");
    }

    @Test
    void spacesAndSymbolsCollapsed() {
        assertThat(PersonSlug.of("  O'Brien  ")).isEqualTo("o-brien");
        assertThat(PersonSlug.of("Anna  --  Berger!")).isEqualTo("anna-berger");
    }

    @Test
    void nameWithoutLettersFallsBack() {
        assertThat(PersonSlug.of("!!! ???")).isEqualTo("person");
        assertThat(PersonSlug.of("李")).isEqualTo("person");
    }

    @Test
    void longNamesAreCut() {
        assertThat(PersonSlug.of("a".repeat(100))).hasSize(PersonSlug.MAX_LENGTH);
    }

    @Test
    void collisionsGetANumber() {
        Set<String> taken = Set.of("anna-berger", "anna-berger-2", "person");

        assertThat(PersonSlug.unique("Anna Berger", taken::contains)).isEqualTo("anna-berger-3");
        assertThat(PersonSlug.unique("Sina Muster", taken::contains)).isEqualTo("sina-muster");
        assertThat(PersonSlug.unique("???", taken::contains)).isEqualTo("person-2");
    }
}
