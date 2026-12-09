package at.elitezettl.kanban.personal;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.language.Language;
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
import jakarta.persistence.EntityManagerFactory;

/**
 * The personal board: default lanes, placement rules, lane management and the {@code personalLane} label.
 */
@QuarkusTest
class PersonalBoardTest {

    private static final String ANNA = FakeKeycloakUsers.ANNA;
    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    PersonalCardPlaceRepository places;

    @Inject
    EntityManagerFactory emf;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    // --- Season ---

    @Test
    void snapshotCarriesTheSeason() {
        clock.set(Instant.parse("2026-12-09T10:00:00Z"));
        assertThat(asAnna().get("/api/me/board").then().statusCode(200).extract().jsonPath().getString("season"))
                .isEqualTo("christmas");
    }

    @Test
    void snapshotWithoutSeason() {
        clock.set(Instant.parse("2026-09-15T10:00:00Z"));
        JsonPath board = asAnna().get("/api/me/board").then().statusCode(200).extract().jsonPath();

        assertThat(board.getMap("")).containsKey("season");
        assertThat(board.getString("season")).isNull();
    }

    // --- Personal lanes ---

    @Test
    void firstVisitCreatesGermanLanesWithAllCardsInTheInbox() {
        Api.createCard("Rechner", ANNA, "cms");
        Api.createCard("Drucker", ANNA, "elektrik");
        Api.createCard("Telefon", ANNA, "cms");
        Api.createCard("Zählerkasten", ANNA, "elektrik");
        Api.createCard("Sinas Karte", SINA, "cms");

        JsonPath board = asAnna().header("Accept-Language", "de-AT,de;q=0.9,en;q=0.5").get("/api/me/board")
                .then().statusCode(200).extract().jsonPath();

        assertThat(board.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet");
        assertThat(board.getList("lanes[0].cards.title")).containsExactlyInAnyOrder("Rechner", "Drucker", "Telefon",
                "Zählerkasten");
        assertThat(board.getList("lanes[1].cards")).isEmpty();
        assertThat(board.getList("boards")).containsExactly("cms", "elektrik");
        assertThat(board.getString("generatedAt")).isNotNull();
    }

    @Test
    void firstVisitInEnglishOrWithTheDefaultLanguage() {
        assertThat(asAnna().header("Accept-Language", "en-US").get("/api/me/board").jsonPath()
                .getList("lanes.name")).containsExactly("Inbox", "In progress", "Waiting");
        // without a supported language the installation's default language applies (de in tests)
        assertThat(asSina().get("/api/me/board").jsonPath().getList("lanes.name"))
                .containsExactly("Eingang", "In Arbeit", "Wartet");
    }

    @Test
    void defaultNamesInEveryLanguageAndFallback() {
        assertThat(DefaultLaneNames.of("fr-CH", Language.EN)).containsExactly("Boîte de réception", "En cours", "En attente");
        assertThat(DefaultLaneNames.of("it", Language.EN)).containsExactly("In arrivo", "In corso", "In attesa");
        assertThat(DefaultLaneNames.of("es-ES", Language.EN)).containsExactly("Bandeja de entrada", "En curso", "En espera");
        assertThat(DefaultLaneNames.of("uk-UA", Language.EN)).containsExactly("Вхідні", "В роботі", "Очікує");
        assertThat(DefaultLaneNames.of("nl, de;q=0.8", Language.EN)).containsExactly("Eingang", "In Arbeit", "Wartet");
        assertThat(DefaultLaneNames.of("nl", Language.EN)).containsExactly("Inbox", "In progress", "Waiting");
        assertThat(DefaultLaneNames.of(null, Language.UK)).containsExactly("Вхідні", "В роботі", "Очікує");
        assertThat(DefaultLaneNames.of(";;;", Language.DE)).containsExactly("Eingang", "In Arbeit", "Wartet");
    }

    @Test
    void namesDoNotChangeWithTheLanguage() {
        german(asAnna()).get("/api/me/board").then().statusCode(200);

        assertThat(asAnna().header("Accept-Language", "en").get("/api/me/board").jsonPath().getList("lanes.name"))
                .containsExactly("Eingang", "In Arbeit", "Wartet");
    }

    // --- Personal board snapshot ---

    @Test
    void cardsAcrossBoardsEachWithItsBoard() {
        Api.createCard("A", ANNA, "cms");
        Api.createCard("B", ANNA, "cms");
        Api.createCard("C", ANNA, "elektrik");

        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        assertThat(board.getList("lanes[0].cards.board")).containsExactlyInAnyOrder("cms", "cms", "elektrik");
        assertThat(board.getList("lanes[0].cards.foreign")).containsOnlyNulls();
        assertThat(board.getList("lanes[0].cards.personalLane")).containsOnly("Eingang");
    }

    @Test
    void filterByBoardKeepsAllLanes() {
        Api.createCard("A", ANNA, "cms");
        Api.createCard("C", ANNA, "elektrik");

        JsonPath board = german(asAnna()).queryParam("board", "elektrik").get("/api/me/board").jsonPath();

        assertThat(board.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet");
        assertThat(board.getList("lanes[0].cards.title")).containsExactly("C");
        assertThat(board.getString("board")).isEqualTo("elektrik");
        assertThat(board.getList("boards")).containsExactly("cms", "elektrik");
    }

    @Test
    void changesAnswerWithTheFilteredBoard() {
        long id = Api.createCard("A", ANNA, "cms");
        Api.createCard("C", ANNA, "elektrik");
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        JsonPath answer = asAnna().queryParam("board", "cms").body(Map.of("laneId", laneId(board, "Wartet")))
                .post("/api/me/cards/" + id + "/place").then().statusCode(200).extract().jsonPath();

        assertThat(answer.getString("board")).isEqualTo("cms");
        assertThat(lane(answer, "Eingang")).isEmpty();
        assertThat(lane(answer, "Wartet")).containsExactly("A");
    }

    @Test
    void invalidFilterIs400() {
        asAnna().queryParam("board", "Elektrik").get("/api/me/board").then().statusCode(400)
                .body("fields.board", org.hamcrest.Matchers.notNullValue());
    }

    // --- Placement follows the assignment ---

    @Test
    void newAssignmentLandsAtTheEndOfTheInbox() {
        Api.createCard("Erste", ANNA);
        german(asAnna()).get("/api/me/board");

        long id = Api.createCard("Offene", null);
        Api.move(id, ANNA, null);

        assertThat(lane(german(asAnna()).get("/api/me/board").jsonPath(), "Eingang")).containsExactly("Erste",
                "Offene");
    }

    @Test
    void finishedCardLeavesAndReopenedLandsAtTheEndOfTheInbox() {
        long id = Api.createCard("Lidl", ANNA);
        Api.createCard("Hofer", ANNA);
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        place(id, laneId(board, "In Arbeit"), 0);

        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        board = german(asAnna()).get("/api/me/board").jsonPath();
        assertThat(lane(board, "In Arbeit")).isEmpty();
        assertThat(lane(board, "Eingang")).containsExactly("Hofer");

        Api.asGeorg().post("/api/cards/" + id + "/reopen").then().statusCode(200);
        assertThat(lane(german(asAnna()).get("/api/me/board").jsonPath(), "Eingang")).containsExactly("Hofer",
                "Lidl");
    }

    @Test
    void personalMoveLeavesTheTeamBoardAlone() {
        long first = Api.createCard("Lidl", ANNA);
        Api.createCard("Hofer", ANNA);
        JsonPath before = Api.asGeorg().get("/api/cards/" + first).jsonPath();
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        place(first, laneId(board, "Wartet"), 0);

        JsonPath after = Api.asGeorg().get("/api/cards/" + first).jsonPath();
        assertThat(after.getString("assignee")).isEqualTo(ANNA);
        assertThat(after.getInt("position")).isEqualTo(before.getInt("position"));
        assertThat(after.getString("updatedAt")).isEqualTo(before.getString("updatedAt"));
        assertThat(after.getString("updatedBy")).isEqualTo(before.getString("updatedBy"));
        assertThat(after.getString("board")).isEqualTo("cms");
        assertThat(after.getString("personalLane")).isEqualTo("Wartet");
    }

    @Test
    void assignedAwayLeavesAndLandsInTheOtherInbox() {
        long id = Api.createCard("Lidl", ANNA);
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        place(id, laneId(board, "Wartet"), 0);
        Api.createCard("Sinas alte Karte", SINA);
        german(asSina()).get("/api/me/board");

        Api.move(id, SINA, null);

        assertThat(lane(german(asAnna()).get("/api/me/board").jsonPath(), "Wartet")).isEmpty();
        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getString("personalLane")).isEqualTo("Eingang");
        assertThat(lane(german(asSina()).get("/api/me/board").jsonPath(), "Eingang"))
                .containsExactly("Sinas alte Karte", "Lidl");
    }

    @Test
    void assignedAwayAndBackLandsInTheInboxAgain() {
        long id = Api.createCard("Lidl", ANNA);
        place(id, laneId(german(asAnna()).get("/api/me/board").jsonPath(), "Wartet"), 0);
        german(asSina()).get("/api/me/board");
        Api.move(id, SINA, null);
        german(asSina()).get("/api/me/board");

        Api.move(id, ANNA, null);

        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        assertThat(lane(board, "Eingang")).containsExactly("Lidl");
        assertThat(lane(german(asSina()).get("/api/me/board").jsonPath(), "Eingang")).isEmpty();
    }

    @Test
    void deletingACardDeletesItsPlace() {
        long id = Api.createCard("Lidl", ANNA);
        german(asAnna()).get("/api/me/board");
        assertThat(QuarkusTransaction.requiringNew().call(() -> places.findById(id))).isNotNull();

        Api.asGeorg().delete("/api/cards/" + id).then().statusCode(204);

        assertThat(QuarkusTransaction.requiringNew().call(() -> places.findById(id))).isNull();
    }

    // --- Managing personal lanes ---

    @Test
    void addAndRenameALane() {
        german(asAnna()).get("/api/me/board");

        JsonPath added = asAnna().body(Map.of("name", " Diese Woche ")).post("/api/me/lanes").then().statusCode(201)
                .extract().jsonPath();
        long id = laneId(added, "Diese Woche");
        JsonPath renamed = asAnna().body(Map.of("name", "Heute")).patch("/api/me/lanes/" + id).then().statusCode(200)
                .extract().jsonPath();

        assertThat(renamed.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet", "Heute");
    }

    @Test
    void moveALane() {
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        JsonPath moved = asAnna().body(Map.of("position", 0)).patch("/api/me/lanes/" + laneId(board, "Wartet"))
                .then().statusCode(200).extract().jsonPath();
        assertThat(moved.getList("lanes.name")).containsExactly("Wartet", "Eingang", "In Arbeit");
        assertThat(moved.getList("lanes.position", Integer.class)).containsExactly(0, 1, 2);

        moved = asAnna().body(Map.of("position", 99)).patch("/api/me/lanes/" + laneId(board, "Wartet")).then()
                .statusCode(200).extract().jsonPath();
        assertThat(moved.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet");
    }

    @Test
    void deleteALaneWithCardsMovesThemToTheEndOfTheInbox() {
        long a = Api.createCard("A", ANNA);
        long b = Api.createCard("B", ANNA);
        Api.createCard("C", ANNA);
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        long waiting = laneId(board, "Wartet");
        place(a, waiting, 0);
        place(b, waiting, 0);

        JsonPath after = asAnna().delete("/api/me/lanes/" + waiting).then().statusCode(200).extract().jsonPath();

        assertThat(after.getList("lanes.name")).containsExactly("Eingang", "In Arbeit");
        assertThat(lane(after, "Eingang")).containsExactly("C", "B", "A");
    }

    @Test
    void deletingTheLastLaneIs409() {
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        asAnna().delete("/api/me/lanes/" + laneId(board, "Eingang")).then().statusCode(200);
        asAnna().delete("/api/me/lanes/" + laneId(board, "In Arbeit")).then().statusCode(200);

        asAnna().delete("/api/me/lanes/" + laneId(board, "Wartet")).then().statusCode(409);

        assertThat(asAnna().get("/api/me/board").jsonPath().getList("lanes.name")).containsExactly("Wartet");
    }

    @Test
    void placingACardOfSomeoneElseIs409() {
        long sinas = Api.createCard("Sinas Karte", SINA);
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        asAnna().body(Map.of("laneId", laneId(board, "Wartet"), "position", 0))
                .post("/api/me/cards/" + sinas + "/place").then().statusCode(409);

        long done = Api.createCard("Erledigt", ANNA);
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);
        asAnna().body(Map.of("laneId", laneId(board, "Wartet"))).post("/api/me/cards/" + done + "/place").then()
                .statusCode(409);
    }

    @Test
    void foreignOrUnknownLaneIs404() {
        long id = Api.createCard("Lidl", ANNA);
        german(asAnna()).get("/api/me/board");
        long sinasLane = laneId(german(asSina()).get("/api/me/board").jsonPath(), "Wartet");

        asAnna().body(Map.of("laneId", sinasLane)).post("/api/me/cards/" + id + "/place").then().statusCode(404);
        asAnna().body(Map.of("name", "X")).patch("/api/me/lanes/" + sinasLane).then().statusCode(404);
        asAnna().delete("/api/me/lanes/" + sinasLane).then().statusCode(404);
        asAnna().delete("/api/me/lanes/999999").then().statusCode(404);
    }

    @Test
    void invalidNamesAre400Or409() {
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();

        asAnna().body(Map.of("name", "  ")).post("/api/me/lanes").then().statusCode(400)
                .body("fields.name", org.hamcrest.Matchers.notNullValue());
        asAnna().body(Map.of("name", "x".repeat(41))).post("/api/me/lanes").then().statusCode(400);
        asAnna().body(Map.of("name", "wartet")).post("/api/me/lanes").then().statusCode(409);
        asAnna().body(Map.of("name", "WARTET")).patch("/api/me/lanes/" + laneId(board, "Eingang")).then()
                .statusCode(409);
        asAnna().body(Map.of("name", "WARTET")).patch("/api/me/lanes/" + laneId(board, "Wartet")).then()
                .statusCode(200);
        asAnna().body(Map.of()).patch("/api/me/lanes/" + laneId(board, "Wartet")).then().statusCode(400);
    }

    @Test
    void placeWithinALaneAndPastTheEnd() {
        long a = Api.createCard("A", ANNA);
        Api.createCard("B", ANNA);
        Api.createCard("C", ANNA);
        JsonPath board = german(asAnna()).get("/api/me/board").jsonPath();
        long inbox = laneId(board, "Eingang");
        List<String> order = lane(board, "Eingang");

        JsonPath after = place(a, inbox, 99);

        List<String> expected = new java.util.ArrayList<>(order);
        expected.remove("A");
        expected.add("A");
        assertThat(lane(after, "Eingang")).isEqualTo(expected);
        asAnna().body(Map.of("laneId", inbox, "position", -1)).post("/api/me/cards/" + a + "/place").then()
                .statusCode(400);
        asAnna().body(Map.of("position", 0)).post("/api/me/cards/" + a + "/place").then().statusCode(400)
                .body("fields.laneId", org.hamcrest.Matchers.notNullValue());
    }

    // --- Personal lane label ---

    @Test
    void labelOnTheTeamBoard() {
        long id = Api.createCard("Lidl", ANNA, "cms");
        place(id, laneId(german(asAnna()).get("/api/me/board").jsonPath(), "In Arbeit"), 0);

        JsonPath team = Api.board("cms");

        assertThat(team.getString("lanes.find { it.username == '" + ANNA + "' }.cards[0].personalLane"))
                .isEqualTo("In Arbeit");
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getString("find { it.id == " + id + " }.personalLane"))
                .isEqualTo("In Arbeit");
    }

    @Test
    void noLabelWithoutPersonalBoardOrAssignee() {
        long sinas = Api.createCard("Sinas Karte", SINA);
        long open = Api.createCard("Offen", null);

        given().auth().oauth2(Tokens.georg()).get("/api/cards/" + sinas).then().body("personalLane",
                equalTo(null));
        given().auth().oauth2(Tokens.georg()).get("/api/cards/" + open).then().body("personalLane", equalTo(null));
    }

    @Test
    void labelCannotBeSent() {
        long id = Api.createCard("Lidl", ANNA);
        german(asAnna()).get("/api/me/board");

        JsonPath patched = Api.asGeorg().body(Map.of("text", "Lidl!", "personalLane", "Wartet"))
                .patch("/api/cards/" + id).then().statusCode(200).extract().jsonPath();

        assertThat(patched.getString("personalLane")).isEqualTo("Eingang");
    }

    @Test
    void doneCardHasNoLabel() {
        long id = Api.createCard("Lidl", ANNA);
        german(asAnna()).get("/api/me/board");

        JsonPath done = Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200).extract().jsonPath();

        assertThat(done.getString("personalLane")).isNull();
    }

    @Test
    void snapshotQueriesDoNotGrowWithTheCards() {
        for (int i = 0; i < 3; i++) {
            Api.createCard("Karte " + i, ANNA, i % 2 == 0 ? "cms" : "elektrik");
        }
        german(asAnna()).get("/api/me/board");
        long few = statements(() -> Api.board("cms"));
        long fewPersonal = statements(() -> german(asAnna()).get("/api/me/board").then().statusCode(200));

        for (int i = 3; i < 30; i++) {
            Api.createCard("Karte " + i, ANNA, i % 2 == 0 ? "cms" : "elektrik");
        }
        german(asAnna()).get("/api/me/board");
        long many = statements(() -> Api.board("cms"));
        long manyPersonal = statements(() -> german(asAnna()).get("/api/me/board").then().statusCode(200));

        assertThat(many).isEqualTo(few);
        assertThat(manyPersonal).isEqualTo(fewPersonal);
    }

    @Test
    void meIsAReservedBoardName() {
        Api.asGeorg().body(Map.of("text", "Karte", "board", "me")).post("/api/cards").then().statusCode(400)
                .body("fields.board", org.hamcrest.Matchers.notNullValue());
    }

    private long statements(Runnable action) {
        Statistics statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        action.run();
        return statistics.getPrepareStatementCount();
    }

    private JsonPath place(long cardId, long laneId, int position) {
        return asAnna().body(Map.of("laneId", laneId, "position", position)).post("/api/me/cards/" + cardId + "/place")
                .then().statusCode(200).extract().jsonPath();
    }

    private static long laneId(JsonPath board, String name) {
        return board.getLong("lanes.find { it.name == '" + name + "' }.id");
    }

    private static List<String> lane(JsonPath board, String name) {
        return board.getList("lanes.find { it.name == '" + name + "' }.cards.title");
    }

    private static RequestSpecification german(RequestSpecification request) {
        return request.header("Accept-Language", "de-AT");
    }

    private static RequestSpecification asAnna() {
        return given().auth().oauth2(Tokens.of(ANNA, "Anna Berger", java.time.Duration.ofMinutes(5)))
                .contentType(ContentType.JSON);
    }

    private static RequestSpecification asSina() {
        return given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON);
    }
}
