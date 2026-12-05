package at.elitezettl.kanban.season;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class SeasonTest {

    @Test
    void priorityOrder() {
        assertThat(Season.values()).extracting(Season::id).containsExactly("valentine", "carnival", "easter",
                "halloween", "christmas", "new-year");
        assertThat(Season.values()).extracting(Season::label).containsExactly("Valentinstag", "Fasching", "Ostern",
                "Halloween", "Weihnachten", "Neujahr");
    }

    @Test
    void fixedWindows() {
        assertThat(Season.VALENTINE.window(2027)).isEqualTo(window("2027-02-14", "2027-02-14"));
        assertThat(Season.HALLOWEEN.window(2026)).isEqualTo(window("2026-10-25", "2026-10-31"));
        assertThat(Season.CHRISTMAS.window(2026)).isEqualTo(window("2026-12-01", "2026-12-27"));
        assertThat(Season.NEW_YEAR.window(2026)).isEqualTo(window("2026-12-28", "2027-01-06"));
    }

    @Test
    void carnivalAndEasterFollowEaster2027() {
        assertThat(Season.CARNIVAL.window(2027)).isEqualTo(window("2027-02-04", "2027-02-09"));
        assertThat(Season.EASTER.window(2027)).isEqualTo(window("2027-03-21", "2027-03-29"));
        assertThat(Season.EASTER.window(2026)).isEqualTo(window("2026-03-29", "2026-04-06"));
    }

    @Test
    void windowsIncludeFirstAndLastDay() {
        assertThat(Season.CHRISTMAS.windowContaining(LocalDate.parse("2026-12-01"))).isPresent();
        assertThat(Season.CHRISTMAS.windowContaining(LocalDate.parse("2026-12-27"))).isPresent();
        assertThat(Season.CHRISTMAS.windowContaining(LocalDate.parse("2026-11-30"))).isEmpty();
        assertThat(Season.CHRISTMAS.windowContaining(LocalDate.parse("2026-12-28"))).isEmpty();
    }

    @Test
    void newYearAcrossTheYearBoundary() {
        assertThat(Season.NEW_YEAR.windowContaining(LocalDate.parse("2027-01-03")))
                .contains(window("2026-12-28", "2027-01-06"));
        assertThat(Season.NEW_YEAR.windowContaining(LocalDate.parse("2026-12-31")))
                .contains(window("2026-12-28", "2027-01-06"));
        assertThat(Season.NEW_YEAR.windowContaining(LocalDate.parse("2027-01-07"))).isEmpty();
        assertThat(Season.NEW_YEAR.nextWindow(LocalDate.parse("2027-01-03")))
                .isEqualTo(window("2026-12-28", "2027-01-06"));
        assertThat(Season.NEW_YEAR.nextWindow(LocalDate.parse("2027-01-10")))
                .isEqualTo(window("2027-12-28", "2028-01-06"));
    }

    @Test
    void nextWindowOn20270110() {
        LocalDate today = LocalDate.parse("2027-01-10");

        assertThat(Season.EASTER.nextWindow(today)).isEqualTo(window("2027-03-21", "2027-03-29"));
        assertThat(Season.CARNIVAL.nextWindow(today)).isEqualTo(window("2027-02-04", "2027-02-09"));
        assertThat(Season.CHRISTMAS.nextWindow(today)).isEqualTo(window("2027-12-01", "2027-12-27"));
    }

    @Test
    void nextWindowAfterThisYearsWindow() {
        assertThat(Season.HALLOWEEN.nextWindow(LocalDate.parse("2026-11-01")))
                .isEqualTo(window("2027-10-25", "2027-10-31"));
    }

    @Test
    void kebabCaseIds() throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(Season.NEW_YEAR)).isEqualTo("\"new-year\"");
        assertThat(Season.byId("new-year")).contains(Season.NEW_YEAR);
        assertThat(Season.byId("NEW_YEAR")).isEmpty();
        assertThat(Season.byId("summer")).isEmpty();
    }

    private static SeasonWindow window(String from, String to) {
        return new SeasonWindow(LocalDate.parse(from), LocalDate.parse(to));
    }
}
