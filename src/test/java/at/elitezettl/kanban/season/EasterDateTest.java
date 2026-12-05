package at.elitezettl.kanban.season;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EasterDateTest {

    @ParameterizedTest
    @CsvSource({ "2024, 2024-03-31", "2025, 2025-04-20", "2026, 2026-04-05", "2027, 2027-03-28", "2028, 2028-04-16",
            "2029, 2029-04-01", "2030, 2030-04-21" })
    void easterSunday(int year, LocalDate expected) {
        assertThat(EasterDate.of(year)).isEqualTo(expected);
    }
}
