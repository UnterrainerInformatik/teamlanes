package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class CardDoneTest {

    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void finishedCardLeavesTheBoardButStaysReadable() {
        Api.createCard("Bleibt", SINA);
        long card = Api.createCard("Anruf Lidl", SINA);
        Api.createCard("Bleibt auch", SINA);

        JsonPath done = RestAssured.given().auth().oauth2(Tokens.sina()).post("/api/cards/" + card + "/done")
                .then().statusCode(200).extract().jsonPath();

        assertThat(done.getBoolean("done")).isTrue();
        assertThat(done.getString("doneBy")).isEqualTo(SINA);
        assertThat(done.getString("doneAt")).isNotNull();
        assertThat(done.getString("assignee")).isEqualTo(SINA);
        assertThat(done.getString("position")).isNull();
        JsonPath board = Api.board();
        assertThat(Api.titlesInLane(board, SINA)).containsExactly("Bleibt", "Bleibt auch");
        assertThat(board.getList("lanes.find { it.username == '" + SINA + "' }.cards.position"))
                .containsExactly(0, 1);
        assertThat(board.getInt("lanes.find { it.username == '" + SINA + "' }.openCardCount")).isEqualTo(2);
        assertThat(Api.asGeorg().get("/api/lanes").jsonPath()
                .getInt("find { it.username == '" + SINA + "' }.openCardCount")).isEqualTo(2);
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("id", Long.class)).doesNotContain(card);
        assertThat(Api.asGeorg().get("/api/cards/" + card).jsonPath().getBoolean("done")).isTrue();
    }

    @Test
    void reopenedCardReturnsToItsLaneByAge() {
        Api.createCard("Erste", SINA);
        clock.advance(Duration.ofHours(1));
        long card = Api.createCard("Zweite", SINA);
        clock.advance(Duration.ofHours(1));
        Api.createCard("Dritte", SINA);
        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);

        JsonPath reopened = Api.asGeorg().post("/api/cards/" + card + "/reopen").then().statusCode(200)
                .extract().jsonPath();

        assertThat(reopened.getBoolean("done")).isFalse();
        assertThat(reopened.getString("doneAt")).isNull();
        assertThat(reopened.getString("assignee")).isEqualTo(SINA);
        assertThat(Api.titlesInLane(Api.board(), SINA)).containsExactly("Erste", "Zweite", "Dritte");
    }

    @Test
    void reopenGoesToOffenWhenTheLastLaneIsInactive() {
        long card = Api.createCard("Anruf Lidl", SINA);
        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);
        keycloak.put(new KeycloakUser("kc-sina", SINA, "Sina", "Muster", SINA, false));
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);

        Api.asGeorg().post("/api/cards/" + card + "/reopen").then().statusCode(200);

        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Anruf Lidl");
    }

    @Test
    void reopeningAnOpenCardIsAConflict() {
        long card = Api.createCard("Offen", null);

        Api.asGeorg().post("/api/cards/" + card + "/reopen").then().statusCode(409);
        Api.asGeorg().post("/api/cards/999999/reopen").then().statusCode(404);
        Api.asGeorg().post("/api/cards/999999/done").then().statusCode(404);
    }
}
