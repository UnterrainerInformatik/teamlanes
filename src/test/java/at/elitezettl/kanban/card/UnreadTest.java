package at.elitezettl.kanban.card;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * Read marks per user: what makes a card unread for whom, and {@code POST /api/cards/{id}/read}.
 */
@QuarkusTest
class UnreadTest {

    private static final String SECONDARY = "hubercms";

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneSync laneSync;

    @Inject
    CardRepository cards;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void newCardFromSomeoneElseIsUnreadUntilRead() {
        long id = createAsSina("Anruf Lidl");

        assertThat(unread(Api.asGeorg(), id)).isTrue();
        assertThat(unread(asSina(), id)).isFalse();

        markRead(Api.asGeorg(), id);

        assertThat(unread(Api.asGeorg(), id)).isFalse();
    }

    @Test
    void ownNewCardIsNotUnread() {
        JsonPath created = Api.asGeorg().body(Map.of("text", "Angebot Drucker")).post("/api/cards").then()
                .statusCode(201).extract().jsonPath();

        assertThat(created.getBoolean("unread")).isFalse();
        assertThat(unread(asSina(), created.getLong("id"))).isTrue();
    }

    @Test
    void someoneElsesTextEditMakesAReadCardUnreadAgain() {
        long id = Api.createCard("Anruf Lidl", FakeKeycloakUsers.GEORG);
        markRead(Api.asGeorg(), id);
        clock.advance(Duration.ofSeconds(1));

        JsonPath edited = asSina().body(Map.of("text", "Anruf Lidl\nGudrun, 0664 123")).patch("/api/cards/" + id)
                .then().statusCode(200).extract().jsonPath();

        assertThat(edited.getBoolean("unread")).isFalse();
        assertThat(unread(Api.asGeorg(), id)).isTrue();
    }

    @Test
    void priorityAndDueDateCountAsContent() {
        long id = Api.createCard("Anruf Lidl", null);
        markRead(asSina(), id);

        for (Map<String, Object> change : List.<Map<String, Object>>of(Map.of("priority", "high"),
                Map.of("dueDate", "2027-01-15"))) {
            clock.advance(Duration.ofSeconds(1));
            Api.asGeorg().body(change).patch("/api/cards/" + id).then().statusCode(200);
            assertThat(unread(asSina(), id)).as("after %s", change).isTrue();
            markRead(asSina(), id);
        }
    }

    @Test
    void movingFinishingAndUnchangedAutosaveDoNotCount() {
        long id = Api.createCard("Anruf Lidl", null);
        markRead(asSina(), id);
        clock.advance(Duration.ofSeconds(1));
        JsonPath card = Api.asGeorg().get("/api/cards/" + id).jsonPath();

        Api.move(id, FakeKeycloakUsers.SINA, null);
        Map<String, Object> same = new HashMap<>();
        same.put("text", card.getString("text"));
        same.put("priority", card.getString("priority"));
        same.put("dueDate", card.getString("dueDate"));
        Api.asGeorg().body(same).patch("/api/cards/" + id).then().statusCode(200);
        Api.asGeorg().body(Map.of("assignee", FakeKeycloakUsers.GEORG)).patch("/api/cards/" + id).then()
                .statusCode(200);

        assertThat(unread(asSina(), id)).isFalse();
    }

    @Test
    void doneCardIsNeverUnreadButReopeningCounts() {
        long id = Api.createCard("Anruf Lidl", null);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);

        assertThat(unread(asSina(), id)).isFalse();

        clock.advance(Duration.ofSeconds(1));
        Api.asGeorg().post("/api/cards/" + id + "/reopen").then().statusCode(200);

        assertThat(unread(asSina(), id)).isTrue();
    }

    @Test
    void doneCardCanBeMarkedRead() {
        long id = createAsSina("Anruf Lidl");
        asSina().post("/api/cards/" + id + "/done").then().statusCode(200);

        markRead(Api.asGeorg(), id);
        asSina().post("/api/cards/" + id + "/reopen").then().statusCode(200);

        // Reopening is a new content change after the mark
        assertThat(unread(Api.asGeorg(), id)).isTrue();
    }

    @Test
    void cardsFromBeforeReadMarksAreReadForEverybody() {
        long id = createAsSina("Alte Karte");
        QuarkusTransaction.requiringNew().run(() -> cards.update(
                "contentChangedAt = null, contentChangedBy = null where id = ?1", id));

        assertThat(unread(Api.asGeorg(), id)).isFalse();
        assertThat(Api.board().getLong("unreadCardCount")).isZero();
    }

    @Test
    void readMarkKeepsTheCardUnchangedAndCanBeRepeated() {
        long id = createAsSina("Anruf Lidl");
        JsonPath before = Api.asGeorg().get("/api/cards/" + id).jsonPath();
        clock.advance(Duration.ofSeconds(1));

        markRead(Api.asGeorg(), id);
        markRead(Api.asGeorg(), id);

        JsonPath after = Api.asGeorg().get("/api/cards/" + id).jsonPath();
        assertThat(after.getString("updatedAt")).isEqualTo(before.getString("updatedAt"));
        assertThat(after.getString("updatedBy")).isEqualTo(FakeKeycloakUsers.SINA);
    }

    @Test
    void readingWithGetDoesNotMarkIt() {
        long id = createAsSina("Anruf Lidl");

        Api.asGeorg().get("/api/cards/" + id).then().statusCode(200);
        Api.asGeorg().get("/api/cards").then().statusCode(200);
        Api.board();

        assertThat(unread(Api.asGeorg(), id)).isTrue();
    }

    @Test
    void unknownCardIs404WithTheUniformBody() {
        Api.asGeorg().post("/api/cards/999999/read").then().statusCode(404)
                .body("status", equalTo(404));
    }

    @Test
    void unreadIsIgnoredInTheBody() {
        long id = createAsSina("Anruf Lidl");

        Api.asGeorg().body(Map.of("unread", false)).patch("/api/cards/" + id).then().statusCode(200);

        assertThat(unread(Api.asGeorg(), id)).isTrue();
    }

    @Test
    void unreadCardCountIsPerCaller() {
        createAsSina("Anruf Lidl");
        createAsSina("Laptop für Lukas");
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.SINA);

        assertThat(Api.board().getLong("unreadCardCount")).isEqualTo(2);
        assertThat(asSina().get("/api/board").then().statusCode(200).extract().jsonPath()
                .getLong("unreadCardCount")).isEqualTo(1);
        assertThat(Api.board().getList("lanes.cards.flatten().findAll { it.unread }.title"))
                .containsExactlyInAnyOrder("Anruf Lidl", "Laptop für Lukas");
    }

    @Test
    void secondaryAccountCountsAsTheMainAccount() {
        keycloak.put(new KeycloakUser("kc-" + SECONDARY, SECONDARY, "Georg", "Huber",
                "georg@example.org", true));
        laneSync.sync();
        RequestSpecification secondary = given()
                .auth().oauth2(Tokens.of(SECONDARY, "Georg Huber", Duration.ofMinutes(5)))
                .contentType(ContentType.JSON);

        long own = secondary.body(Map.of("text", "Rechnung Hofer")).post("/api/cards").then().statusCode(201)
                .extract().jsonPath().getLong("id");
        long sinas = createAsSina("Anruf Lidl");
        given().auth().oauth2(Tokens.of(SECONDARY, "Georg Huber", Duration.ofMinutes(5)))
                .post("/api/cards/" + sinas + "/read").then().statusCode(204);

        assertThat(unread(Api.asGeorg(), own)).isFalse();
        assertThat(unread(Api.asGeorg(), sinas)).isFalse();
    }

    private static boolean unread(RequestSpecification as, long id) {
        return as.get("/api/cards/" + id).then().statusCode(200).extract().jsonPath().getBoolean("unread");
    }

    private static void markRead(RequestSpecification as, long id) {
        as.post("/api/cards/" + id + "/read").then().statusCode(204);
    }

    private static RequestSpecification asSina() {
        return given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON);
    }

    private static long createAsSina(String text) {
        return asSina().body(Map.of("text", text)).post("/api/cards").then().statusCode(201).extract().jsonPath()
                .getLong("id");
    }
}
