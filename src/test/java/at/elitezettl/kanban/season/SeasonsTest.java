package at.elitezettl.kanban.season;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.DayWatcher;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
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

@QuarkusTest
class SeasonsTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @TestHTTPResource("/api/board/events")
    URI events;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    BoardChangedRecorder recorder;

    @Inject
    SeasonService seasons;

    @Inject
    DayWatcher watcher;

    @BeforeEach
    void reset() {
        testData.reset();
        recorder.clear();
    }

    @Test
    void calendarWindow() {
        assertThat(seasons.current(LocalDate.parse("2026-12-24"))).contains(Season.CHRISTMAS);
        assertThat(seasons.current(LocalDate.parse("2027-01-03"))).contains(Season.NEW_YEAR);
        assertThat(seasons.current(LocalDate.parse("2027-02-14"))).contains(Season.VALENTINE);
    }

    @Test
    void nothing() {
        assertThat(seasons.current(LocalDate.parse("2026-07-15"))).isEmpty();
    }

    @Test
    void extraDateWins() {
        put("christmas", "[\"2026-12-04\"]").statusCode(200);

        assertThat(seasons.current(LocalDate.parse("2026-12-04"))).contains(Season.CHRISTMAS);
    }

    @Test
    void extraDateOverAnotherWindow() {
        put("carnival", "[\"2027-02-14\"]").statusCode(200);

        assertThat(seasons.current(LocalDate.parse("2027-02-14"))).contains(Season.CARNIVAL);
    }

    @Test
    void list() {
        clock.set(Instant.parse("2026-12-04T10:00:00Z"));
        put("christmas", "[\"2026-12-04\"]").statusCode(200);

        JsonPath list = Api.asGeorg().get("/api/seasons").then().statusCode(200).extract().jsonPath();

        assertThat(list.getString("current")).isEqualTo("christmas");
        assertThat(list.getList("seasons.id")).containsExactly("valentine", "carnival", "easter", "halloween",
                "christmas", "new-year");
        assertThat(list.getString("seasons[4].label")).isEqualTo("Weihnachten");
        assertThat(list.getString("seasons[4].nextWindow.from")).isEqualTo("2026-12-01");
        assertThat(list.getString("seasons[4].nextWindow.to")).isEqualTo("2026-12-27");
        assertThat(list.getList("seasons[4].extraDates")).containsExactly("2026-12-04");
        assertThat(list.getList("seasons[0].extraDates")).isEmpty();
    }

    @Test
    void listOn20270110() {
        clock.set(Instant.parse("2027-01-10T10:00:00Z"));

        JsonPath list = Api.asGeorg().get("/api/seasons").then().statusCode(200).extract().jsonPath();

        assertThat(list.getString("current")).isNull();
        assertThat(list.getString("seasons.find { it.id == 'easter' }.nextWindow.from")).isEqualTo("2027-03-21");
        assertThat(list.getString("seasons.find { it.id == 'easter' }.nextWindow.to")).isEqualTo("2027-03-29");
        assertThat(list.getString("seasons.find { it.id == 'carnival' }.nextWindow.from")).isEqualTo("2027-02-04");
        assertThat(list.getString("seasons.find { it.id == 'carnival' }.nextWindow.to")).isEqualTo("2027-02-09");
    }

    @Test
    void setReplacesSortsAndRemovesDuplicates() {
        put("easter", "[\"2027-04-30\"]").statusCode(200);

        JsonPath answer = put("easter", "[\"2027-05-07\", \"2027-04-30\", \"2027-05-07\"]").statusCode(200)
                .extract().jsonPath();

        assertThat(answer.getString("id")).isEqualTo("easter");
        assertThat(answer.getString("label")).isEqualTo("Ostern");
        assertThat(answer.getList("extraDates")).containsExactly("2027-04-30", "2027-05-07");
        put("easter", "[\"2027-05-07\"]").statusCode(200);
        assertThat(extraDates("easter")).containsExactly("2027-05-07");
    }

    @Test
    void emptyArrayRemovesAll() {
        put("christmas", "[\"2026-12-04\", \"2026-11-30\"]").statusCode(200);

        assertThat(put("christmas", "[]").statusCode(200).extract().jsonPath().getList("extraDates")).isEmpty();
        assertThat(extraDates("christmas")).isEmpty();
    }

    @Test
    void dateTakenByAnotherSeason() {
        put("carnival", "[\"2027-03-01\"]").statusCode(200);
        put("easter", "[\"2027-04-30\"]").statusCode(200);

        String message = put("easter", "[\"2027-04-30\", \"2027-03-01\"]").statusCode(409).extract().jsonPath()
                .getString("message");

        assertThat(message).contains("2027-03-01", "Fasching");
        assertThat(extraDates("easter")).containsExactly("2027-04-30");
        assertThat(extraDates("carnival")).containsExactly("2027-03-01");
    }

    @Test
    void notAnAdministrator() {
        put("christmas", "[\"2026-12-24\"]").statusCode(200);

        given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON).body("[\"2026-12-04\"]")
                .put("/api/seasons/christmas/extra-dates").then()
                .statusCode(403)
                .body("message", equalTo("Only administrators may do this."));

        assertThat(extraDates("christmas")).containsExactly("2026-12-24");
        given().auth().oauth2(Tokens.sina()).get("/api/seasons").then().statusCode(200);
    }

    @Test
    void unknownSeason() {
        put("summer", "[]").statusCode(404);
    }

    @Test
    void badDate() {
        JsonPath answer = put("christmas", "[\"04.12.2026\"]").statusCode(400).extract().jsonPath();

        assertThat(answer.getString("fields.dates")).contains("04.12.2026");
        put("christmas", "{\"dates\": []}").statusCode(400);
        put("christmas", "[null]").statusCode(400);
    }

    @Test
    void atMostHundredDates() {
        LocalDate start = LocalDate.parse("2030-01-01");
        String hundredAndOne = IntStream.range(0, 101).mapToObj(i -> "\"" + start.plusDays(i) + "\"")
                .reduce((a, b) -> a + "," + b).map(dates -> "[" + dates + "]").orElseThrow();

        put("christmas", hundredAndOne).statusCode(400);
        assertThat(extraDates("christmas")).isEmpty();
    }

    @Test
    void boardCarriesTheSeason() {
        clock.set(Instant.parse("2026-07-15T10:00:00Z"));
        assertThat(Api.board().getString("season")).isNull();

        clock.set(Instant.parse("2026-12-24T10:00:00Z"));
        assertThat(Api.board().getString("season")).isEqualTo("christmas");
    }

    @Test
    void settingTodayPushesOnceAndOnlyWhenTodaysSeasonChanges() {
        clock.set(Instant.parse("2026-11-15T10:00:00Z"));

        put("christmas", "[\"2026-12-24\"]").statusCode(200);
        assertThat(recorder.committed()).isEmpty();

        put("christmas", "[\"2026-12-24\", \"2026-11-15\"]").statusCode(200);
        assertThat(recorder.committed()).extracting(BoardChanged::reason).containsExactly("season dates changed");
        assertThat(Api.board().getString("season")).isEqualTo("christmas");

        recorder.clear();
        put("carnival", "[\"2027-03-01\"]").statusCode(200);
        put("christmas", "[\"2026-11-15\"]").statusCode(200);
        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void switchedOnForTodayReachesTheStream() throws Exception {
        clock.set(Instant.parse("2026-11-15T10:00:00Z"));
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            assertThat(new JsonPath(stream.nextSnapshot(WAIT).data()).getString("season")).isNull();
            stream.collect(Duration.ofMillis(500));

            put("christmas", "[\"2026-11-15\"]").statusCode(200);

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            assertThat(new JsonPath(next.data()).getString("season")).isEqualTo("christmas");
        }
    }

    @Test
    void switchAtMidnightOnAnEmptyBoard() throws Exception {
        clock.set(Instant.parse("2026-11-30T22:59:00Z"));
        watcher.check();
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            assertThat(new JsonPath(stream.nextSnapshot(WAIT).data()).getString("season")).isNull();
            stream.collect(Duration.ofMillis(500));
            clock.set(Instant.parse("2026-11-30T23:01:00Z"));

            assertThat(watcher.check()).isTrue();

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            assertThat(new JsonPath(next.data()).getString("season")).isEqualTo("christmas");
        }
        clock.set(Instant.parse("2026-12-01T23:01:00Z"));
        assertThat(watcher.check()).isFalse();
    }

    private static io.restassured.response.ValidatableResponse put(String season, String body) {
        return Api.asGeorg().body(body).put("/api/seasons/" + season + "/extra-dates").then();
    }

    private static List<String> extraDates(String season) {
        return Api.asGeorg().get("/api/seasons").then().statusCode(200).extract().jsonPath()
                .getList("seasons.find { it.id == '" + season + "' }.extraDates");
    }
}
