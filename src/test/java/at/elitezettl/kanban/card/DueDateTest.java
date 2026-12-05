package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * Days until due and overdue in the board's time zone (Europe/Vienna) and the snapshot after local midnight.
 */
@QuarkusTest
class DueDateTest {

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    DayWatcher watcher;

    @Inject
    BoardChangedRecorder recorder;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void dueTomorrow() {
        clock.set(Instant.parse("2026-11-19T13:00:00Z"));

        long id = createDue("2026-11-20");

        assertThat(card(id).getInt("dueInDays")).isEqualTo(1);
    }

    @Test
    void dueTodayAlreadyAfterMidnightInViennaWhileUtcIsStillTheDayBefore() {
        clock.set(Instant.parse("2026-11-19T23:30:00Z"));

        long id = createDue("2026-11-20");

        assertThat(card(id).getInt("dueInDays")).isZero();
        assertThat(Api.board().getInt("lanes[0].cards[0].dueInDays")).isZero();
    }

    @Test
    void overdueAfterTheDueDay() {
        clock.set(Instant.parse("2026-11-19T09:00:00Z"));
        long id = createDue("2026-11-20");

        clock.set(Instant.parse("2026-11-22T09:00:00Z"));

        JsonPath card = card(id);
        assertThat(card.getInt("dueInDays")).isEqualTo(-2);
        assertThat(card.getBoolean("overdue")).isTrue();
    }

    @Test
    void watcherPushesOneSnapshotWhenTheDateChangesInVienna() {
        clock.set(Instant.parse("2026-11-19T22:50:00Z"));
        long id = createDue("2026-11-21");
        watcher.check();
        recorder.clear();
        assertThat(watcher.check()).isFalse();
        assertThat(recorder.committed()).isEmpty();

        clock.advance(Duration.ofMinutes(20));

        assertThat(watcher.check()).isTrue();
        assertThat(recorder.committed()).hasSize(1);
        assertThat(card(id).getInt("dueInDays")).isEqualTo(1);
        recorder.clear();
        watcher.check();
        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void turnsOverdueAfterLocalMidnightWithOneBoardPush() {
        clock.set(Instant.parse("2026-11-19T16:00:00Z"));
        long id = createDue("2026-11-19");
        watcher.check();
        clock.set(Instant.parse("2026-11-19T22:50:00Z"));
        assertThat(watcher.check()).isFalse();
        assertThat(card(id).getBoolean("overdue")).isFalse();
        recorder.clear();

        clock.advance(Duration.ofMinutes(20));

        assertThat(watcher.check()).isTrue();
        assertThat(recorder.committed()).hasSize(1);
        assertThat(card(id).getBoolean("overdue")).isTrue();
        assertThat(Api.board().getInt("overdueCardCount")).isEqualTo(1);
    }

    @Test
    void watcherStaysQuietAtMidnightWithoutOpenCards() {
        clock.set(Instant.parse("2026-11-19T22:50:00Z"));
        long id = Api.createCard("Erledigt", FakeKeycloakUsers.SINA);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        watcher.check();
        recorder.clear();

        clock.advance(Duration.ofMinutes(20));

        watcher.check();
        assertThat(recorder.committed()).isEmpty();
    }

    static long createDue(String dueDate) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", "Anruf Lidl (Gudrun)");
        body.put("dueDate", dueDate);
        return Api.asGeorg().body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }

    static JsonPath card(long id) {
        return Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).extract().jsonPath();
    }
}
