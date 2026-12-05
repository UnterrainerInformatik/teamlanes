package at.elitezettl.kanban.live;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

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
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

@QuarkusTest
class BoardEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @TestHTTPResource("/api/board/events")
    URI events;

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
    void firstEventIsTheSnapshot() throws Exception {
        Api.createCard("Offene Karte", null);
        Api.createCard("Georgs Karte", FakeKeycloakUsers.GEORG);

        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            assertThat(stream.status()).isEqualTo(200);
            assertThat(stream.header("Content-Type")).startsWith("text/event-stream");
            assertThat(stream.header("Cache-Control")).contains("no-cache");
            assertThat(stream.header("X-Accel-Buffering")).isEqualTo("no");
            Message first = stream.nextSnapshot(WAIT);

            assertThat(first).isNotNull();
            JsonPath snapshot = new JsonPath(first.data());
            JsonPath board = Api.board();
            assertThat(snapshot.getList("lanes")).isEqualTo(board.getList("lanes"));
            assertThat(snapshot.getInt("overdueCardCount")).isEqualTo(board.getInt("overdueCardCount"));
        }
    }

    @Test
    void anotherUsersChangeArrives() throws Exception {
        long card = Api.createCard("Anruf Lidl", null);
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            stream.nextSnapshot(WAIT);

            given().auth().oauth2(Tokens.sina()).contentType("application/json")
                    .body("{\"assignee\": \"" + FakeKeycloakUsers.SINA + "\"}")
                    .post("/api/cards/" + card + "/move").then().statusCode(200);

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            assertThat(Api.titlesInLane(new JsonPath(next.data()), FakeKeycloakUsers.SINA))
                    .containsExactly("Anruf Lidl");
        }
    }

    @Test
    void changeOnAnotherBoard() throws Exception {
        Api.createCard("Rechner", FakeKeycloakUsers.GEORG, "cms");
        try (SseTestClient stream = SseTestClient.open(URI.create(events + "?board=cms"), Tokens.georg())) {
            stream.nextSnapshot(WAIT);
            settle(stream);

            asSina().body("{\"text\": \"Zählerkasten\", \"assignee\": \"" + FakeKeycloakUsers.GEORG
                    + "\", \"board\": \"elektrik\"}").post("/api/cards").then().statusCode(201);

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            JsonPath snapshot = new JsonPath(next.data());
            assertThat(snapshot.getString("board")).isEqualTo("cms");
            assertThat(Api.titlesInLane(snapshot, FakeKeycloakUsers.GEORG)).containsExactly("Rechner", "Zählerkasten");
            assertThat(snapshot.getList("lanes.find { it.username == '" + FakeKeycloakUsers.GEORG
                    + "' }.cards.foreign")).containsExactly(false, true);
        }
    }

    @Test
    void streamsOfOneUserOnTwoBoardsAndTheKiosk() throws Exception {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA, "cms");
        Api.createCard("Zählerkasten", FakeKeycloakUsers.SINA, "elektrik");
        try (SseTestClient cms = SseTestClient.open(URI.create(events + "?board=cms"), Tokens.georg());
                SseTestClient kiosk = SseTestClient.open(URI.create(events + "?board=cms&kiosk=1"), Tokens.georg());
                SseTestClient elektrik = SseTestClient.open(URI.create(events + "?board=elektrik"),
                        Tokens.georg())) {
            assertThat(new JsonPath(cms.nextSnapshot(WAIT).data()).getList("lanes.username"))
                    .containsExactly(null, FakeKeycloakUsers.GEORG, FakeKeycloakUsers.SINA);
            assertThat(new JsonPath(kiosk.nextSnapshot(WAIT).data()).getList("lanes.username"))
                    .containsExactly(null, FakeKeycloakUsers.SINA);
            JsonPath forElektrik = new JsonPath(elektrik.nextSnapshot(WAIT).data());
            assertThat(forElektrik.getString("board")).isEqualTo("elektrik");
            assertThat(Api.titlesInLane(forElektrik, FakeKeycloakUsers.SINA))
                    .containsExactly("Zählerkasten", "Anruf Lidl");
        }
    }

    @Test
    void cardTurningOverdueOvernightIsPushed() throws Exception {
        clock.set(Instant.parse("2026-11-19T16:00:00Z"));
        createDue("2026-11-19");
        watcher.check();
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            stream.nextSnapshot(WAIT);
            clock.set(Instant.parse("2026-11-19T23:10:00Z"));

            watcher.check();

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            JsonPath snapshot = new JsonPath(next.data());
            assertThat(snapshot.getBoolean("lanes[0].cards[0].overdue")).isTrue();
            assertThat(snapshot.getInt("lanes[0].cards[0].dueInDays")).isEqualTo(-1);
        }
    }

    @Test
    void dueCountMovesOnAtMidnight() throws Exception {
        clock.set(Instant.parse("2026-11-19T16:00:00Z"));
        createDue("2026-11-20");
        watcher.check();
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            assertThat(new JsonPath(stream.nextSnapshot(WAIT).data()).getInt("lanes[0].cards[0].dueInDays"))
                    .isEqualTo(1);
            clock.set(Instant.parse("2026-11-19T23:10:00Z"));

            watcher.check();

            Message next = stream.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            assertThat(new JsonPath(next.data()).getInt("lanes[0].cards[0].dueInDays")).isZero();
        }
    }

    @Test
    void failedChangeSendsNothing() throws Exception {
        long card = Api.createCard("Erledigt", null);
        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            stream.nextSnapshot(WAIT);
            settle(stream);

            Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(409);

            assertThat(stream.collect(Duration.ofSeconds(1))).isEmpty();
        }
    }

    @Test
    void burstsAreCoalesced() throws Exception {
        long a = Api.createCard("A", null);
        long b = Api.createCard("B", null);
        long c = Api.createCard("C", null);
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            stream.nextSnapshot(WAIT);
            settle(stream);

            Api.move(a, FakeKeycloakUsers.SINA, null);
            Api.move(b, FakeKeycloakUsers.SINA, null);
            Api.move(c, FakeKeycloakUsers.SINA, null);

            List<Message> received = stream.collect(Duration.ofSeconds(1)).stream().filter(Message::isSnapshot)
                    .toList();
            assertThat(received).hasSizeBetween(1, 2);
            assertThat(Api.titlesInLane(new JsonPath(received.getLast().data()), FakeKeycloakUsers.SINA))
                    .containsExactly("A", "B", "C");
        }
    }

    @Test
    void eachStreamSeesItsOwnUnreadState() throws Exception {
        long card = Api.createCard("Anruf Lidl", null);
        try (SseTestClient georg = SseTestClient.open(events, Tokens.georg());
                SseTestClient sina = SseTestClient.open(events, Tokens.sina())) {
            georg.nextSnapshot(WAIT);
            sina.nextSnapshot(WAIT);
            settle(georg);
            settle(sina);

            asSina().body("{\"text\": \"Anruf Lidl\\nGudrun, 0664 123\"}").patch("/api/cards/" + card).then()
                    .statusCode(200);

            JsonPath forGeorg = new JsonPath(georg.nextSnapshot(WAIT).data());
            JsonPath forSina = new JsonPath(sina.nextSnapshot(WAIT).data());
            assertThat(forGeorg.getBoolean("lanes[0].cards[0].unread")).isTrue();
            assertThat(forGeorg.getInt("unreadCardCount")).isEqualTo(1);
            assertThat(forSina.getBoolean("lanes[0].cards[0].unread")).isFalse();
            assertThat(forSina.getInt("unreadCardCount")).isZero();
        }
    }

    @Test
    void readMarkReachesOnlyTheReadersStreams() throws Exception {
        long card;
        try (SseTestClient georg = SseTestClient.open(events, Tokens.georg());
                SseTestClient sina = SseTestClient.open(events, Tokens.sina())) {
            georg.nextSnapshot(WAIT);
            sina.nextSnapshot(WAIT);
            card = asSina().body("{\"text\": \"Anruf Lidl\"}").post("/api/cards").then().statusCode(201)
                    .extract().jsonPath().getLong("id");
            assertThat(new JsonPath(georg.nextSnapshot(WAIT).data()).getInt("unreadCardCount")).isEqualTo(1);
            sina.nextSnapshot(WAIT);
            settle(georg);
            settle(sina);

            Api.asGeorg().post("/api/cards/" + card + "/read").then().statusCode(204);

            Message next = georg.nextSnapshot(WAIT);
            assertThat(next).isNotNull();
            assertThat(new JsonPath(next.data()).getBoolean("lanes[0].cards[0].unread")).isFalse();
            assertThat(new JsonPath(next.data()).getInt("unreadCardCount")).isZero();
            assertThat(sina.collect(Duration.ofSeconds(1)).stream().filter(Message::isSnapshot)).isEmpty();
        }
    }

    @Test
    void aChangeAndReadMarksInOneBurstGiveOneSnapshotPerStream() throws Exception {
        long a = Api.createCard("A", null);
        long b = Api.createCard("B", null);
        try (SseTestClient georg = SseTestClient.open(events, Tokens.georg());
                SseTestClient sina = SseTestClient.open(events, Tokens.sina())) {
            georg.nextSnapshot(WAIT);
            sina.nextSnapshot(WAIT);
            settle(georg);
            settle(sina);

            asSina().post("/api/cards/" + a + "/read").then().statusCode(204);
            Api.move(b, FakeKeycloakUsers.SINA, null);
            asSina().post("/api/cards/" + b + "/read").then().statusCode(204);

            List<Message> forGeorg = georg.collect(Duration.ofSeconds(1)).stream().filter(Message::isSnapshot)
                    .toList();
            List<Message> forSina = sina.collect(Duration.ofSeconds(1)).stream().filter(Message::isSnapshot)
                    .toList();
            assertThat(forGeorg).hasSizeBetween(1, 2);
            assertThat(forSina).hasSizeBetween(1, 2);
            assertThat(new JsonPath(forSina.getLast().data()).getInt("unreadCardCount")).isZero();
        }
    }

    private static RequestSpecification asSina() {
        return given().auth().oauth2(Tokens.sina()).contentType("application/json");
    }

    /** Lets a snapshot still pending from the set-up arrive, so the test sees only its own events. */
    private static void settle(SseTestClient stream) throws InterruptedException {
        stream.collect(Duration.ofMillis(500));
    }

    @Test
    void streamNeedsAToken() throws Exception {
        try (SseTestClient stream = SseTestClient.open(events, null)) {
            assertThat(stream.status()).isEqualTo(401);
        }
    }

    @Test
    void tokenInTheQueryStringIsNotAccepted() throws Exception {
        URI withQuery = URI.create(events + "?access_token=" + Tokens.georg());
        try (SseTestClient stream = SseTestClient.open(withQuery, null)) {
            assertThat(stream.status()).isEqualTo(401);
        }
    }

    private static void createDue(String dueDate) {
        Api.asGeorg().body(Map.of("text", "Angebot", "dueDate", dueDate)).post("/api/cards").then().statusCode(201);
    }
}
