package at.elitezettl.kanban.lane;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class LanesTest {

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void listsOffenFirstThenAllActiveLanesByDisplayNameIncludingEmptyOnes() {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);

        JsonPath lanes = Api.asGeorg().get("/api/lanes").then().statusCode(200).extract().jsonPath();

        assertThat(lanes.getList("displayName")).containsExactly("Offen", "Anna Berger", "Georg Huber",
                "Sina Muster");
        assertThat(lanes.getString("[0].kind")).isEqualTo("OPEN");
        assertThat(lanes.getString("[0].username")).isNull();
        assertThat(lanes.getString("[1].kind")).isEqualTo("PERSON");
        assertThat(lanes.getInt("find { it.username == '" + FakeKeycloakUsers.SINA + "' }.openCardCount"))
                .isEqualTo(1);
        assertThat(lanes.getInt("find { it.username == '" + FakeKeycloakUsers.GEORG + "' }.openCardCount"))
                .isZero();
        assertThat(lanes.getMap("[1]")).containsKeys("kind", "username", "firstName", "lastName", "displayName",
                "email", "active", "openCardCount", "quickPickRank");
    }

    @Test
    void busiestPeopleGetAQuickPickRankTiesInLaneOrder() {
        addPeople("Luki", "Sabrina");
        cards(FakeKeycloakUsers.GEORG, 5);
        cards(FakeKeycloakUsers.SINA, 3);
        cards("luki", 3);
        cards("sabrina", 1);
        cards(null, 8);
        long done = Api.createCard("Erledigt", FakeKeycloakUsers.ANNA);
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);

        JsonPath lanes = Api.asGeorg().get("/api/lanes").jsonPath();

        assertThat(lanes.getList("displayName")).containsExactly("Offen", "Anna Berger", "Georg Huber",
                "Luki Test", "Sabrina Test", "Sina Muster");
        assertThat(lanes.getList("quickPickRank")).containsExactly(null, null, 1, 2, 4, 3);
    }

    @Test
    void atMostSixLanesAreRanked() {
        addPeople("Paul", "Petra", "Peter", "Pia", "Pius");
        for (String username : List.of(FakeKeycloakUsers.GEORG, FakeKeycloakUsers.SINA, FakeKeycloakUsers.ANNA,
                "paul", "petra", "peter", "pia", "pius")) {
            cards(username, 1);
        }

        List<Integer> ranks = Api.asGeorg().get("/api/lanes").jsonPath().getList("quickPickRank");

        assertThat(ranks.stream().filter(Objects::nonNull).sorted().toList())
                .containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test
    void emptyAndInactiveLanesAreNotRanked() {
        cards(FakeKeycloakUsers.SINA, 2);
        cards(FakeKeycloakUsers.ANNA, 3);
        keycloak.remove("kc-anna");
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);

        JsonPath lanes = Api.asGeorg().get("/api/lanes").jsonPath();

        assertThat(lanes.getList("displayName")).containsExactly("Offen", "Anna Berger", "Georg Huber",
                "Sina Muster");
        assertThat(lanes.getList("quickPickRank")).containsExactly(null, null, null, 1);
    }

    private void addPeople(String... firstNames) {
        for (String firstName : firstNames) {
            String username = firstName.toLowerCase();
            keycloak.put(new KeycloakUser("kc-" + username, username, firstName, "Test",
                    username + "@cms-building.at", true));
        }
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);
    }

    private static void cards(String assignee, int count) {
        for (int i = 0; i < count; i++) {
            Api.createCard("Karte " + i, assignee);
        }
    }

    @Test
    void inactiveLanesAreListedOnlyWhileTheyHoldOpenCards() {
        long card = Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        keycloak.remove("kc-sina");
        keycloak.remove("kc-anna");
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);

        assertThat(usernames()).containsExactly(null, FakeKeycloakUsers.GEORG, FakeKeycloakUsers.SINA);

        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);

        assertThat(usernames()).containsExactly(null, FakeKeycloakUsers.GEORG);
    }

    @Test
    void firstCardOfTheBoardMakesTheLaneAppear() {
        Api.createCard("Zählerkasten", FakeKeycloakUsers.SINA, "elektrik");

        assertThat(Api.board("cms").getList("lanes.displayName")).containsExactly("Offen", "Georg Huber");

        long first = Api.createCard("Rechner einrichten", FakeKeycloakUsers.SINA, "cms");

        assertThat(Api.board("cms").getList("lanes.displayName"))
                .containsExactly("Offen", "Georg Huber", "Sina Muster");

        Api.move(first, null, null);

        assertThat(Api.board("cms").getList("lanes.displayName")).containsExactly("Offen", "Georg Huber");
    }

    @Test
    void lastCardOfTheBoardFinishedOrDeletedRemovesTheLane() {
        long done = Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA, "cms");
        long deleted = Api.createCard("Angebot", FakeKeycloakUsers.ANNA, "cms");
        Api.createCard("Zählerkasten", FakeKeycloakUsers.SINA, "elektrik");

        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);
        Api.asGeorg().delete("/api/cards/" + deleted).then().statusCode(204);

        assertThat(Api.board("cms").getList("lanes.displayName")).containsExactly("Offen", "Georg Huber");
    }

    @Test
    void ownLaneIsAlwaysThere() {
        JsonPath board = Api.board("cms");

        assertThat(board.getList("lanes.displayName")).containsExactly("Offen", "Georg Huber");
        assertThat(Api.titlesInLane(board, FakeKeycloakUsers.GEORG)).isEmpty();
    }

    @Test
    void ownLaneFollowsOffenAndTheOthersAreOrderedByDisplayName() {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        Api.createCard("Rechner", FakeKeycloakUsers.GEORG);

        assertThat(Api.board().getList("lanes.displayName")).containsExactly("Offen", "Georg Huber",
                "Sina Muster");
        assertThat(given().auth().oauth2(Tokens.of(FakeKeycloakUsers.ANNA, "Anna Berger", Duration.ofMinutes(5)))
                .queryParam("board", "cms").get("/api/board").then().statusCode(200).extract().jsonPath()
                .getList("lanes.displayName"))
                .containsExactly("Offen", "Anna Berger", "Georg Huber", "Sina Muster");
    }

    @Test
    void kioskViewHasNoOwnLane() {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        Api.createCard("Rechner", FakeKeycloakUsers.ANNA);

        assertThat(Api.asGeorg().queryParam("board", "cms").queryParam("kiosk", "1").get("/api/board").then()
                .statusCode(200).extract().jsonPath().getList("lanes.displayName"))
                .containsExactly("Offen", "Anna Berger", "Sina Muster");
    }

    private static List<String> usernames() {
        return Api.asGeorg().get("/api/lanes").jsonPath().getList("username");
    }
}
