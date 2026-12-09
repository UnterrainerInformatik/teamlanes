package at.elitezettl.kanban.personal;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.DayWatcher;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.SseTestClient;
import at.elitezettl.kanban.support.SseTestClient.Message;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * The personal board stream and the team streams after personal changes.
 */
@QuarkusTest
class PersonalBoardEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final String ANNA = FakeKeycloakUsers.ANNA;

    @TestHTTPResource("/api/me/board/events")
    URI personalEvents;

    @TestHTTPResource("/api/board/events?board=cms")
    URI teamEvents;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    DayWatcher watcher;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void firstEventIsThePersonalBoard() throws Exception {
        Api.createCard("Lidl", ANNA);

        try (SseTestClient stream = SseTestClient.open(personalEvents, anna())) {
            assertThat(stream.status()).isEqualTo(200);
            assertThat(stream.header("Cache-Control")).contains("no-cache");
            Message first = stream.nextSnapshot(WAIT);

            assertThat(first).isNotNull();
            JsonPath snapshot = new JsonPath(first.data());
            assertThat(snapshot.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet");
            assertThat(snapshot.getList("lanes[0].cards.title")).containsExactly("Lidl");
        }
    }

    @Test
    void someoneAssignsMeACard() throws Exception {
        long id = Api.createCard("Lidl", null);
        try (SseTestClient stream = SseTestClient.open(personalEvents, anna())) {
            stream.nextSnapshot(WAIT);

            Api.move(id, ANNA, null);

            assertThat(snapshotWhere(stream, s -> s.getList("lanes[0].cards.title").contains("Lidl"))).isNotNull();
        }
    }

    @Test
    void personalMoveReachesTeamAndPersonalStreams() throws Exception {
        long id = Api.createCard("Lidl", ANNA, "cms");
        JsonPath board = given().auth().oauth2(anna()).get("/api/me/board").jsonPath();
        long waiting = board.getLong("lanes.find { it.name == 'Wartet' }.id");

        try (SseTestClient team = SseTestClient.open(teamEvents, Tokens.georg());
                SseTestClient personal = SseTestClient.open(personalEvents, anna())) {
            team.nextSnapshot(WAIT);
            personal.nextSnapshot(WAIT);

            given().auth().oauth2(anna()).contentType(ContentType.JSON).body(Map.of("laneId", waiting))
                    .post("/api/me/cards/" + id + "/place").then().statusCode(200);

            assertThat(snapshotWhere(team, s -> "Wartet".equals(
                    s.getString("lanes.find { it.username == '" + ANNA + "' }.cards[0].personalLane")))).isNotNull();
            assertThat(snapshotWhere(personal,
                    s -> List.of("Lidl").equals(s.getList("lanes.find { it.name == 'Wartet' }.cards.title"))))
                    .isNotNull();
        }
    }

    @Test
    void filterIsKeptInTheStream() throws Exception {
        Api.createCard("Lidl", ANNA, "cms");
        Api.createCard("Zähler", ANNA, "elektrik");

        try (SseTestClient stream = SseTestClient.open(URI.create(personalEvents + "?board=elektrik"), anna())) {
            JsonPath snapshot = new JsonPath(stream.nextSnapshot(WAIT).data());

            assertThat(snapshot.getList("lanes[0].cards.title")).containsExactly("Zähler");
        }
    }

    @Test
    void seasonSwitchesAtMidnightWithoutOpenCards() throws Exception {
        clock.set(Instant.parse("2026-11-30T22:59:00Z"));
        watcher.check();
        try (SseTestClient stream = SseTestClient.open(personalEvents, anna())) {
            assertThat(new JsonPath(stream.nextSnapshot(WAIT).data()).getString("season")).isNull();
            stream.collect(Duration.ofMillis(500));
            clock.set(Instant.parse("2026-11-30T23:01:00Z"));

            assertThat(watcher.check()).isTrue();

            assertThat(snapshotWhere(stream, s -> "christmas".equals(s.getString("season")))).isNotNull();
        }
    }

    @Test
    void seasonSwitchedOnForTodayReachesThePersonalStream() throws Exception {
        clock.set(Instant.parse("2026-11-15T10:00:00Z"));
        try (SseTestClient stream = SseTestClient.open(personalEvents, anna())) {
            assertThat(new JsonPath(stream.nextSnapshot(WAIT).data()).getString("season")).isNull();
            stream.collect(Duration.ofMillis(500));

            Api.asGeorg().body("[\"2026-11-15\"]").put("/api/seasons/christmas/extra-dates").then().statusCode(200);

            assertThat(snapshotWhere(stream, s -> "christmas".equals(s.getString("season")))).isNotNull();
        }
    }

    /**
     * The first snapshot that fulfils {@code condition}, skipping older ones still under way from the set-up (the
     * first visit announces the new labels), or {@code null} when none arrives in time.
     */
    private static JsonPath snapshotWhere(SseTestClient stream, Predicate<JsonPath> condition)
            throws InterruptedException {
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (System.nanoTime() < deadline) {
            Message next = stream.nextSnapshot(Duration.ofNanos(deadline - System.nanoTime()));
            if (next == null) {
                return null;
            }
            JsonPath snapshot = new JsonPath(next.data());
            if (condition.test(snapshot)) {
                return snapshot;
            }
        }
        return null;
    }

    private static String anna() {
        return Tokens.of(ANNA, "Anna Berger", Duration.ofMinutes(5));
    }
}
