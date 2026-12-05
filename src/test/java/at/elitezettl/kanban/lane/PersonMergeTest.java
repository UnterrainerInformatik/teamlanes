package at.elitezettl.kanban.lane;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.FakeMergeDomains;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

@QuarkusTest
class PersonMergeTest {

    private static final String SECONDARY = "hubercms";
    private static final KeycloakUser SECONDARY_USER = new KeycloakUser("kc-hubercms", SECONDARY, "Georg",
            "Huber", "georg@example.org", true);

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    FakeMergeDomains mergeDomains;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void twoAccountsBecomeOneLaneAndTheCardsMoveToItsEnd() {
        long own = Api.createCard("Angebot Drucker", FakeKeycloakUsers.GEORG);
        separateSecondary();
        long first = createAsSecondary("Anruf Lidl", SECONDARY);
        long second = createAsSecondary("Laptop für Lukas", SECONDARY);
        long finished = createAsSecondary("Rechnung Hofer", SECONDARY);
        asSecondary().post("/api/cards/" + finished + "/done").then().statusCode(200);

        JsonPath lanes = mergeAll();

        assertThat(lanes.getList("username")).containsOnlyOnce(FakeKeycloakUsers.GEORG).doesNotContain(SECONDARY);
        assertThat(lanes.getList("displayName").stream().filter("Georg Huber"::equals)).hasSize(1);
        JsonPath board = Api.board();
        assertThat(Api.titlesInLane(board, FakeKeycloakUsers.GEORG))
                .containsExactly("Angebot Drucker", "Anruf Lidl", "Laptop für Lukas");
        assertThat(board.getList("lanes.username")).doesNotContain(SECONDARY);
        JsonPath moved = Api.asGeorg().get("/api/cards/" + first).jsonPath();
        assertThat(moved.getString("assignee")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(moved.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(moved.getString("createdByName")).isEqualTo("Georg Huber");
        assertThat(Api.asGeorg().get("/api/cards/" + own).jsonPath().getInt("position")).isZero();
        assertThat(Api.asGeorg().get("/api/cards/" + second).jsonPath().getInt("position")).isEqualTo(2);
        JsonPath done = Api.asGeorg().queryParam("assignee", FakeKeycloakUsers.GEORG).get("/api/cards/done")
                .jsonPath();
        assertThat(done.getList("cards.id", Long.class)).containsExactly(finished);
        assertThat(done.getString("cards[0].lastAssignee")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(Api.asGeorg().queryParam("assignee", SECONDARY).get("/api/cards/done").jsonPath()
                .getInt("total")).as("a secondary account counts as its main account").isEqualTo(1);
        JsonPath reopened = Api.asGeorg().post("/api/cards/" + finished + "/reopen").then().statusCode(200)
                .extract().jsonPath();
        assertThat(reopened.getString("assignee")).isEqualTo(FakeKeycloakUsers.GEORG);
    }

    @Test
    void mergedHighCardsJoinTheHighBlockOfTheMainLane() {
        long ownHigh = Api.createCard("Server Halle 2", FakeKeycloakUsers.GEORG);
        Api.asGeorg().body(Map.of("priority", "high")).patch("/api/cards/" + ownHigh).then().statusCode(200);
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.GEORG);
        separateSecondary();
        createAsSecondary("Anruf Lidl", SECONDARY);
        long urgent = createAsSecondary("Firewall", SECONDARY);
        Api.asGeorg().body(Map.of("priority", "high")).patch("/api/cards/" + urgent).then().statusCode(200);

        mergeAll();

        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG))
                .containsExactly("Server Halle 2", "Firewall", "Angebot Drucker", "Anruf Lidl");
        assertThat(Api.board().getList("lanes.find { it.username == '" + FakeKeycloakUsers.GEORG
                + "' }.cards.position")).containsExactly(0, 1, 2, 3);
    }

    @Test
    void anExistingMergeMovesNothingOnLaterSyncs() {
        separateSecondary();
        createAsSecondary("Anruf Lidl", SECONDARY);
        mergeAll();
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.GEORG);
        long card = Api.createCard("Laptop für Lukas", FakeKeycloakUsers.GEORG);
        Api.move(card, FakeKeycloakUsers.GEORG, 0);

        sync();

        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG))
                .containsExactly("Laptop für Lukas", "Anruf Lidl", "Angebot Drucker");
    }

    @Test
    void theFirstDomainInTheListIsTheMainAccount() {
        keycloak.put(new KeycloakUser("kc-lena-info", "lena.info", "Lena", "Gruber", "lena@example.org", true));
        keycloak.put(new KeycloakUser("kc-lena-cms", "lena.cms", "Lena", "Gruber", "lena@cms-building.at", true));
        keycloak.put(new KeycloakUser("kc-lena-ez", "lena.ez", "Lena", "Gruber", "lena@Elite-Zettl.at", true));

        JsonPath lanes = sync();

        assertThat(lanes.getList("username")).contains("lena.ez").doesNotContain("lena.info", "lena.cms");
    }

    @Test
    void amongEqualDomainsTheOldestLaneIsTheMainAccount() {
        keycloak.put(new KeycloakUser("kc-lena-1", "lena.1", "Lena", "Gruber", "lena1@cms-building.at", true));
        sync();
        keycloak.put(new KeycloakUser("kc-lena-2", "lena.2", "Lena", "Gruber", "lena2@cms-building.at", true));

        assertThat(sync().getList("username")).contains("lena.1").doesNotContain("lena.2");
    }

    @Test
    void caseAccentsAndSpacesDoNotMatter() {
        keycloak.put(new KeycloakUser("kc-elena-1", "elena.1", "Elena", "Schneeweiß", "elena@cms-building.at",
                true));
        keycloak.put(new KeycloakUser("kc-elena-2", "elena.2", " élena ", "schneeweiss", "elena@example.org",
                true));

        assertThat(sync().getList("username")).contains("elena.1").doesNotContain("elena.2");
    }

    @Test
    void unlistedDomainsAndBlankNamesStaySeparate() {
        keycloak.put(new KeycloakUser("kc-sina-gmail", "sina.gmail", "Sina", "Muster", "sina@gmail.com", true));
        keycloak.put(new KeycloakUser("kc-max-1", "max.1", "Max", "", "max1@cms-building.at", true));
        keycloak.put(new KeycloakUser("kc-max-2", "max.2", "Max", null, "max2@cms-building.at", true));
        keycloak.put(new KeycloakUser("kc-hans-1", "hans.1", "Hans", "Moser", null, true));
        keycloak.put(new KeycloakUser("kc-hans-2", "hans.2", "Hans", "Moser", "hans@cms-building.at", true));

        assertThat(sync().getList("username")).contains(FakeKeycloakUsers.SINA, "sina.gmail", "max.1", "max.2",
                "hans.1", "hans.2");
    }

    @Test
    void cardsForTheSecondaryAccountLandInTheMainLane() {
        keycloak.put(SECONDARY_USER);
        sync();

        long id = Api.createCard("Anruf Lidl", SECONDARY);
        long other = Api.createCard("Angebot Drucker", null);
        Api.move(other, SECONDARY, null);
        long patched = Api.createCard("Toner bestellen", null);
        Api.asGeorg().body(Map.of("assignee", SECONDARY)).patch("/api/cards/" + patched).then().statusCode(200)
                .body("assignee", equalTo(FakeKeycloakUsers.GEORG));

        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getString("assignee"))
                .isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG))
                .containsExactly("Anruf Lidl", "Angebot Drucker", "Toner bestellen");
        assertThat(Api.asGeorg().queryParam("assignee", SECONDARY).get("/api/cards").jsonPath()
                .getList("title")).containsExactly("Anruf Lidl", "Angebot Drucker", "Toner bestellen");
    }

    @Test
    void aDisabledMainAccountEndsTheMerge() {
        keycloak.put(SECONDARY_USER);
        sync();
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.GEORG);
        keycloak.put(new KeycloakUser("kc-georg", FakeKeycloakUsers.GEORG, "Georg", "Huber",
                FakeKeycloakUsers.GEORG, false));

        JsonPath lanes = sync();

        assertThat(lanes.getInt("find { it.username == '" + SECONDARY + "' }.openCardCount")).isZero();
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG)).containsExactly("Anruf Lidl");
    }

    @Test
    void aChangedListBringsTheLaneBackEmptyWithItsColour() {
        separateSecondary();
        int colour = colourOf(sync(), SECONDARY);
        createAsSecondary("Anruf Lidl", SECONDARY);
        mergeAll();

        mergeDomains.set("elite-zettl.at", "cms-building.at");
        JsonPath lanes = sync();

        assertThat(colourOf(lanes, SECONDARY)).isEqualTo(colour);
        assertThat(lanes.getInt("find { it.username == '" + SECONDARY + "' }.openCardCount")).isZero();
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG)).containsExactly("Anruf Lidl");
    }

    @Test
    void theSecondaryAccountActsAsTheMainAccount() {
        keycloak.put(SECONDARY_USER);
        sync();

        asSecondary().get("/api/me").then().statusCode(200)
                .body("username", equalTo(FakeKeycloakUsers.GEORG))
                .body("displayName", equalTo("Georg Huber"))
                .body("email", equalTo(FakeKeycloakUsers.GEORG));
        long id = createAsSecondary("Anruf Lidl", null);
        JsonPath done = asSecondary().post("/api/cards/" + id + "/done").then().statusCode(200).extract().jsonPath();

        assertThat(done.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(done.getString("createdByName")).isEqualTo("Georg Huber");
        assertThat(done.getString("updatedBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(done.getString("doneBy")).isEqualTo(FakeKeycloakUsers.GEORG);
    }

    @Test
    void theSecondaryAccountSeesTheMainAccountsCardsInTheBoardList() {
        keycloak.put(SECONDARY_USER);
        sync();
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.GEORG, "cms");
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA, "elektrik");

        JsonPath boards = asSecondary().get("/api/boards").then().statusCode(200).extract().jsonPath();

        assertThat(boards.getList("name")).containsExactly("cms", "elektrik");
        assertThat(boards.getList("myOpenCardCount")).containsExactly(1, 0);
    }

    /** Adds the secondary account while its domain is not merged, so it has a lane of its own. */
    private void separateSecondary() {
        mergeDomains.set("elite-zettl.at", "cms-building.at");
        keycloak.put(SECONDARY_USER);
        sync();
    }

    private JsonPath mergeAll() {
        mergeDomains.reset();
        return sync();
    }

    private static RequestSpecification asSecondary() {
        return given().auth().oauth2(Tokens.of(SECONDARY, "Georg Huber", Duration.ofMinutes(5)))
                .contentType(ContentType.JSON);
    }

    private static long createAsSecondary(String text, String assignee) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("assignee", assignee);
        return asSecondary().body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }

    private static int colourOf(JsonPath lanes, String username) {
        return lanes.getInt("find { it.username == '" + username + "' }.colorIndex");
    }

    private static JsonPath sync() {
        return Api.asGeorg().post("/api/lanes/sync").then().statusCode(200).extract().jsonPath();
    }
}
