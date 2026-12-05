package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

@QuarkusTest
@TestProfile(TimeZoneProfile.class)
class TimeZoneTest {

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void daysUntilDueFollowTheConfiguredZone() {
        // 11:00 UTC is already 01:00 on the next day in Kiritimati (UTC+14), still the same day in Vienna.
        clock.set(Instant.parse("2026-11-19T11:00:00Z"));

        long id = DueDateTest.createDue("2026-11-20");

        assertThat(DueDateTest.card(id).getInt("dueInDays")).isZero();
    }
}
