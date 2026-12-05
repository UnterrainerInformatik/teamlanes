package at.elitezettl.kanban.lane;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class LaneSyncTest {

    private static final String NEW_USER = "lukas.neu@cms-building.at";

    /** Indices of the light accents blue and green in {@link LanePalette}. */
    private static final int BLUE = 0;
    private static final int GREEN = 2;

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneRepository laneRepository;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void newUserGetsALaneThatTakesCards() {
        keycloak.put(new KeycloakUser("kc-lukas", NEW_USER, "Lukas", "Neu", NEW_USER, true));

        JsonPath lanes = sync();

        assertThat(lanes.getString("find { it.username == '" + NEW_USER + "' }.displayName")).isEqualTo("Lukas Neu");
        long id = Api.createCard("Laptop für Lukas", NEW_USER);
        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getString("assignee")).isEqualTo(NEW_USER);
    }

    @Test
    void changedNamesAreUpdated() {
        keycloak.put(new KeycloakUser("kc-sina", FakeKeycloakUsers.SINA, "Sina", "Muster-Huber",
                FakeKeycloakUsers.SINA, true));

        JsonPath lanes = sync();

        String sina = "find { it.username == '" + FakeKeycloakUsers.SINA + "' }";
        assertThat(lanes.getString(sina + ".displayName")).isEqualTo("Sina Muster-Huber");
        assertThat(lanes.getString(sina + ".lastName")).isEqualTo("Muster-Huber");
    }

    @Test
    void displayNameFallsBackToTheUserName() {
        keycloak.put(new KeycloakUser("kc-lukas", NEW_USER, null, "", NEW_USER, true));

        assertThat(sync().getString("find { it.username == '" + NEW_USER + "' }.displayName")).isEqualTo(NEW_USER);
    }

    @Test
    void disabledUserKeepsTheLaneWithItsOpenCards() {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.SINA);
        keycloak.put(new KeycloakUser("kc-sina", FakeKeycloakUsers.SINA, "Sina", "Muster", FakeKeycloakUsers.SINA,
                false));

        sync();

        JsonPath board = Api.board();
        String sina = "lanes.find { it.username == '" + FakeKeycloakUsers.SINA + "' }";
        assertThat(board.getBoolean(sina + ".active")).isFalse();
        assertThat(board.getList(sina + ".cards")).hasSize(2);
        Api.asGeorg().body(Map.of("text", "Noch eine Aufgabe", "assignee", FakeKeycloakUsers.SINA))
                .post("/api/cards").then().statusCode(400).body("fields", hasKey("assignee"));
    }

    @Test
    void removedUserBecomesInactiveAndReturnsWhenEnabledAgain() {
        keycloak.remove("kc-anna");
        sync();
        Api.asGeorg().body(Map.of("text", "Aufgabe", "assignee", FakeKeycloakUsers.ANNA))
                .post("/api/cards").then().statusCode(400);

        keycloak.reset();
        sync();

        Api.createCard("Aufgabe", FakeKeycloakUsers.ANNA);
    }

    @Test
    void onlyAdministratorsMaySync() {
        keycloak.put(new KeycloakUser("kc-lukas", NEW_USER, "Lukas", "Neu", NEW_USER, true));

        given().auth().oauth2(Tokens.sina()).post("/api/lanes/sync").then().statusCode(403)
                .body("message", equalTo("Only administrators may do this."));

        assertThat(Api.asGeorg().get("/api/lanes").jsonPath().getList("username")).doesNotContain(NEW_USER);
    }

    @Test
    void unreachableKeycloakLeavesTheLanesUnchanged() {
        List<Object> before = Api.asGeorg().get("/api/lanes").jsonPath().getList("$");
        keycloak.remove("kc-sina");
        keycloak.setUnreachable(true);

        Api.asGeorg().post("/api/lanes/sync").then().statusCode(503);

        assertThat(Api.asGeorg().get("/api/lanes").jsonPath().getList("$")).isEqualTo(before);
    }

    @Test
    void lanesAreColouredInLaneOrderAndOffenHasNoColour() {
        JsonPath lanes = Api.asGeorg().get("/api/lanes").jsonPath();

        assertThat(lanes.getList("displayName")).containsExactly("Offen", "Anna Berger", "Georg Huber",
                "Sina Muster");
        List<Integer> colours = lanes.getList("colorIndex", Integer.class);
        assertThat(colours.getFirst()).isNull();
        assertThat(colours.get(1)).isZero();
        assertEachFarthestFromTheOneBefore(colours.subList(1, colours.size()));
    }

    @Test
    void twelveLanesShareNoColourAndTheThirteenthAvoidsItsNeighbours() {
        for (int i = 3; i < LaneSync.COLOR_COUNT; i++) {
            keycloak.put(user(i));
        }
        List<Integer> twelve = personColours(sync());
        assertThat(twelve).hasSize(LaneSync.COLOR_COUNT).doesNotHaveDuplicates();

        keycloak.put(user(12));
        JsonPath lanes = sync();

        // Lane order: ..., Person 11, Person 12, Sina Muster; every colour is used once, so all are candidates.
        int colour = colorOf(lanes, user(12).username());
        int before = colorOf(lanes, user(11).username());
        int after = colorOf(lanes, FakeKeycloakUsers.SINA);
        for (int other = 0; other < LaneSync.COLOR_COUNT; other++) {
            assertThat(nearest(colour, before, after)).isGreaterThanOrEqualTo(nearest(other, before, after));
        }
    }

    @Test
    void newLaneBetweenGreenAndBlueGetsTheFreeColourFarthestFromBoth() {
        setColour(FakeKeycloakUsers.ANNA, GREEN);
        setColour(FakeKeycloakUsers.GEORG, BLUE);
        int sina = colorOf(FakeKeycloakUsers.SINA);
        // "Bernd Neu" sorts between Anna Berger (green) and Georg Huber (blue).
        keycloak.put(new KeycloakUser("kc-bernd", NEW_USER, "Bernd", "Neu", NEW_USER, true));

        int colour = colorOf(sync(), NEW_USER);

        assertThat(colour).isNotIn(GREEN, BLUE, sina);
        for (int other = 0; other < LaneSync.COLOR_COUNT; other++) {
            if (other != GREEN && other != BLUE && other != sina) {
                assertThat(nearest(colour, GREEN, BLUE)).isGreaterThanOrEqualTo(nearest(other, GREEN, BLUE));
            }
        }
        assertThat(colorOf(FakeKeycloakUsers.ANNA)).isEqualTo(GREEN);
        assertThat(colorOf(FakeKeycloakUsers.GEORG)).isEqualTo(BLUE);
        assertThat(colorOf(FakeKeycloakUsers.SINA)).isEqualTo(sina);
    }

    @Test
    void recolouringFromNothingGivesDistinctColoursThatSurviveALaterInsertion() {
        for (int i = 3; i < LaneSync.COLOR_COUNT; i++) {
            keycloak.put(user(i));
        }
        sync();
        QuarkusTransaction.requiringNew().run(() -> laneRepository.update("colorIndex = null"));

        List<Integer> colours = personColours(sync());

        assertThat(colours).hasSize(LaneSync.COLOR_COUNT).doesNotHaveDuplicates();
        assertEachFarthestFromTheOneBefore(colours);

        keycloak.put(new KeycloakUser("kc-bernd", NEW_USER, "Bernd", "Neu", NEW_USER, true));
        List<Object> withBernd = sync().getList("findAll { it.username != '" + NEW_USER + "' }.colorIndex");
        assertThat(withBernd.subList(1, withBernd.size())).isEqualTo(colours);
    }

    @Test
    void colourOfADisabledLaneIsFreeForTheNextPerson() {
        for (int i = 3; i < LaneSync.COLOR_COUNT; i++) {
            keycloak.put(user(i));
        }
        sync();
        KeycloakUser four = user(4);
        int fourColour = colorOf(four.username());
        keycloak.put(new KeycloakUser(four.id(), four.username(), four.firstName(), four.lastName(), four.email(),
                false));
        keycloak.put(user(12));

        sync();

        assertThat(colorOf(user(12).username())).isEqualTo(fourColour);
        assertThat(QuarkusTransaction.requiringNew()
                .call(() -> laneRepository.findByUsername(four.username()).orElseThrow().colorIndex))
                .isEqualTo(fourColour);
    }

    @Test
    void renameAndDeactivationKeepTheColour() {
        int colour = colorOf(FakeKeycloakUsers.SINA);
        keycloak.put(new KeycloakUser("kc-sina", FakeKeycloakUsers.SINA, "Sina", "Aaron", FakeKeycloakUsers.SINA,
                true));
        sync();
        assertThat(colorOf(FakeKeycloakUsers.SINA)).isEqualTo(colour);

        keycloak.remove("kc-sina");
        sync();
        keycloak.reset();
        sync();

        assertThat(colorOf(FakeKeycloakUsers.SINA)).isEqualTo(colour);
    }

    @Test
    void lanesWithoutColourAreColouredOnTheNextSync() {
        List<Object> before = Api.asGeorg().get("/api/lanes").jsonPath().getList("colorIndex");
        QuarkusTransaction.requiringNew().run(() -> laneRepository.update("colorIndex = null"));

        sync();

        assertThat(Api.asGeorg().get("/api/lanes").jsonPath().getList("colorIndex")).isEqualTo(before);
    }

    @Test
    void boardLaneCarriesTheColourAgainAfterAnEmptyPeriod() {
        int colour = colorOf(FakeKeycloakUsers.SINA);
        long id = Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.SINA);

        JsonPath board = Api.board();

        assertThat(board.getInt("lanes.find { it.username == '" + FakeKeycloakUsers.SINA + "' }.colorIndex"))
                .isEqualTo(colour);
        assertThat(board.getString("lanes.find { it.kind == 'OPEN' }.colorIndex")).isNull();
    }

    /** Each colour after the first is, among those not used before it, the one farthest from its predecessor. */
    private static void assertEachFarthestFromTheOneBefore(List<Integer> colours) {
        for (int i = 1; i < colours.size(); i++) {
            int previous = colours.get(i - 1);
            List<Integer> taken = colours.subList(0, i);
            for (int other = 0; other < LaneSync.COLOR_COUNT; other++) {
                if (!taken.contains(other)) {
                    assertThat(LanePalette.distance(colours.get(i), previous))
                            .as("colour of lane %d", i)
                            .isGreaterThanOrEqualTo(LanePalette.distance(other, previous));
                }
            }
        }
    }

    private static double nearest(int colour, int before, int after) {
        return Math.min(LanePalette.distance(colour, before), LanePalette.distance(colour, after));
    }

    private void setColour(String username, int colour) {
        QuarkusTransaction.requiringNew()
                .run(() -> laneRepository.update("colorIndex = ?1 where username = ?2", colour, username));
    }

    private static KeycloakUser user(int number) {
        String username = "person" + number + "@cms-building.at";
        return new KeycloakUser("kc-person" + number, username, "Person", String.format("%02d", number), username,
                true);
    }

    private static int colorOf(String username) {
        return colorOf(Api.asGeorg().get("/api/lanes").jsonPath(), username);
    }

    private static int colorOf(JsonPath lanes, String username) {
        return lanes.getInt("find { it.username == '" + username + "' }.colorIndex");
    }

    /** Colours of the person lanes in lane order. */
    private static List<Integer> personColours(JsonPath lanes) {
        List<Integer> colours = lanes.getList("colorIndex", Integer.class);
        return colours.subList(1, colours.size());
    }

    private static JsonPath sync() {
        return Api.asGeorg().post("/api/lanes/sync").then().statusCode(200).extract().jsonPath();
    }
}
