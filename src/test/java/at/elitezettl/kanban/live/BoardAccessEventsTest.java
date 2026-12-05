package at.elitezettl.kanban.live;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.SseTestClient;
import at.elitezettl.kanban.support.SseTestClient.Message;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Event streams apply the board access of the user who opened them, and a wall screen never shows cards of another
 * protected board.
 */
@QuarkusTest
class BoardAccessEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String HOLDER = Tokens.withBoardRoles(GEORG, "Georg Huber", "accounting");

    @TestHTTPResource("/api/board/events")
    URI events;

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
        keycloak.setRoleMembers("accounting", GEORG);
        given().auth().oauth2(HOLDER).contentType(ContentType.JSON).body(Map.of("role", "accounting"))
                .put("/api/boards/accounting/access").then().statusCode(200);
    }

    private static void createCard(String text, String board) {
        given().auth().oauth2(HOLDER).contentType(ContentType.JSON)
                .body(Map.of("text", text, "assignee", GEORG, "board", board)).post("/api/cards").then()
                .statusCode(201);
    }

    /** Every snapshot of {@code stream} until it is quiet, the one sent on connect included. */
    private static List<String> snapshotsAfter(SseTestClient stream, Runnable change) throws InterruptedException {
        Message first = stream.nextSnapshot(WAIT);
        assertThat(first).isNotNull();
        change.run();
        return stream.collect(Duration.ofSeconds(2)).stream().filter(Message::isSnapshot).map(Message::data).toList();
    }

    @Test
    void streamWithoutTheRoleNeverReceivesTheCard() throws Exception {
        try (SseTestClient stream = SseTestClient.open(URI.create(events + "?board=cms"), Tokens.sina())) {
            List<String> snapshots = snapshotsAfter(stream, () -> {
                createCard("Rechnung geheim", "accounting");
                createCard("Drucker", "cms");
            });

            assertThat(snapshots).isNotEmpty();
            assertThat(snapshots).allSatisfy(json -> assertThat(json).doesNotContain("Rechnung geheim"));
            assertThat(snapshots.getLast()).contains("Drucker");
        }
    }

    @Test
    void holderStreamShowsTheCardInTheLane() throws Exception {
        try (SseTestClient stream = SseTestClient.open(URI.create(events + "?board=cms"), HOLDER)) {
            List<String> snapshots = snapshotsAfter(stream, () -> createCard("Rechnung geheim", "accounting"));

            assertThat(snapshots.getLast()).contains("Rechnung geheim");
        }
    }

    @Test
    void wallScreenWithTheRoleShowsOnlyItsOwnProtectedBoard() throws Exception {
        try (SseTestClient cms = SseTestClient.open(URI.create(events + "?board=cms&kiosk=1"), HOLDER);
                SseTestClient accounting = SseTestClient.open(URI.create(events + "?board=accounting&kiosk=1"),
                        HOLDER)) {
            assertThat(accounting.nextSnapshot(WAIT)).isNotNull();
            List<String> cmsSnapshots = snapshotsAfter(cms, () -> {
                createCard("Rechnung geheim", "accounting");
                createCard("Drucker", "cms");
            });
            List<String> accountingSnapshots = accounting.collect(Duration.ofSeconds(1)).stream()
                    .filter(Message::isSnapshot).map(Message::data).toList();

            assertThat(cmsSnapshots.getLast()).contains("Drucker").doesNotContain("Rechnung geheim");
            assertThat(accountingSnapshots.getLast()).contains("Rechnung geheim");
        }
    }

    @Test
    void streamOfABoardProtectedMeanwhileIsClosed() throws Exception {
        given().auth().oauth2(HOLDER).contentType(ContentType.JSON)
                .body(Map.of("text", "Zählerkasten", "board", "elektrik")).post("/api/cards").then().statusCode(201);
        try (SseTestClient stream = SseTestClient.open(URI.create(events + "?board=elektrik"), Tokens.sina())) {
            Message first = stream.nextSnapshot(WAIT);
            assertThat(first).isNotNull();
            assertThat(first.data()).contains("Zählerkasten");

            given().auth().oauth2(HOLDER).contentType(ContentType.JSON).body(Map.of("role", "accounting"))
                    .put("/api/boards/elektrik/access").then().statusCode(200);

            assertThat(stream.nextSnapshot(WAIT)).isNull();
            assertThat(stream.awaitEnd(WAIT)).isTrue();
        }
        try (SseTestClient again = SseTestClient.open(URI.create(events + "?board=elektrik"), Tokens.sina())) {
            assertThat(again.status()).isEqualTo(404);
        }
    }

    @Test
    void streamOfAnInvisibleBoardIsRefused() throws Exception {
        try (SseTestClient stream = SseTestClient.open(URI.create(events + "?board=accounting"), Tokens.sina())) {
            assertThat(stream.status()).isEqualTo(404);
        }
    }
}
