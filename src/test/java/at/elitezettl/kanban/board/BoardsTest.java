package at.elitezettl.kanban.board;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * Boards: the board of a card, the board list and the per-board view.
 */
@QuarkusTest
class BoardsTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void cardCreatedOnABoard() {
        long id = Api.createCard("Zählerkasten Halle 2", null, "elektrik");

        Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).body("board", equalTo("elektrik"));
    }

    @Test
    void defaultBoard() {
        long id = Api.createCard("Rechner einrichten", null);

        Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).body("board", equalTo("cms"));
    }

    @Test
    void boardCannotBeChanged() {
        long id = Api.createCard("Zählerkasten", SINA, "elektrik");

        Api.asGeorg().body(Map.of("board", "cms", "text", "Zählerkasten tauschen")).patch("/api/cards/" + id)
                .then().statusCode(200).body("board", equalTo("elektrik"));
        Api.move(id, GEORG, 0, "cms");

        Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).body("board", equalTo("elektrik"))
                .body("assignee", equalTo(GEORG));
    }

    @Test
    void reservedOrInvalidNameCreatesNoCard() {
        for (String board : List.of("api", "CMS", "", "-x")) {
            Api.asGeorg().body(Map.of("text", "Karte", "board", board)).post("/api/cards").then()
                    .statusCode(400).body("fields", hasKey("board"));
        }

        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("id")).isEmpty();
    }

    @Test
    void cardsOfOneBoard() {
        Api.createCard("Rechner", GEORG, "cms");
        Api.createCard("Zählerkasten", GEORG, "elektrik");
        Api.createCard("Leitung", null, "elektrik");

        assertThat(Api.asGeorg().queryParam("board", "elektrik").get("/api/cards").then().statusCode(200)
                .extract().jsonPath().getList("title")).containsExactly("Leitung", "Zählerkasten");
        assertThat(Api.asGeorg().queryParam("board", "elektrik").queryParam("assignee", GEORG).get("/api/cards")
                .then().statusCode(200).extract().jsonPath().getList("title")).containsExactly("Zählerkasten");
        assertThat(Api.asGeorg().queryParam("assignee", GEORG).get("/api/cards").then().statusCode(200)
                .extract().jsonPath().getList("title")).containsExactly("Rechner", "Zählerkasten");
        Api.asGeorg().queryParam("board", "Elektrik").get("/api/cards").then().statusCode(400)
                .body("fields", hasKey("board"));
    }

    @Test
    void boardsWithAndWithoutOpenCards() {
        Api.createCard("Eins", null, "cms");
        Api.createCard("Zwei", GEORG, "cms");
        Api.createCard("Drei", null, "elektrik");
        long done = Api.createCard("Fertig", null, "elite");
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);

        JsonPath boards = Api.asGeorg().get("/api/boards").then().statusCode(200).extract().jsonPath();

        assertThat(boards.getList("name")).containsExactly("cms", "elektrik", "elite");
        assertThat(boards.getList("openCardCount")).containsExactly(2, 1, 0);
        assertThat(boards.getList("deletable")).containsExactly(false, false, true);
    }

    @Test
    void myCardsPerBoard() {
        Api.createCard("Eins", GEORG, "cms");
        Api.createCard("Zwei", GEORG, "cms");
        Api.createCard("Drei", SINA, "cms");
        Api.createCard("Vier", null, "cms");
        Api.createCard("Leitung", SINA, "elektrik");

        JsonPath boards = Api.asGeorg().get("/api/boards").then().statusCode(200).extract().jsonPath();

        assertThat(boards.getList("name")).containsExactly("cms", "elektrik");
        assertThat(boards.getList("openCardCount")).containsExactly(4, 1);
        assertThat(boards.getList("myOpenCardCount")).containsExactly(2, 0);
        assertThat(given().auth().oauth2(Tokens.sina()).get("/api/boards").then().statusCode(200).extract()
                .jsonPath().getList("myOpenCardCount")).containsExactly(1, 1);
    }

    @Test
    void myDoneCardDoesNotCount() {
        long mine = Api.createCard("Zählerkasten", GEORG, "elektrik");
        Api.createCard("Leitung", SINA, "elektrik");
        Api.createCard("Schalter", GEORG, "elite");
        Api.asGeorg().post("/api/cards/" + mine + "/done").then().statusCode(200);
        long onlyCard = Api.createCard("Rechner", GEORG, "cms");
        Api.asGeorg().post("/api/cards/" + onlyCard + "/done").then().statusCode(200);

        JsonPath boards = Api.asGeorg().get("/api/boards").then().statusCode(200).extract().jsonPath();

        assertThat(boards.getList("name")).containsExactly("cms", "elektrik", "elite");
        assertThat(boards.getList("myOpenCardCount")).containsExactly(0, 0, 1);
    }

    @Test
    void validNameOfAnEmptyBoard() {
        JsonPath board = Api.board("elektrik");

        assertThat(board.getString("board")).isEqualTo("elektrik");
        assertThat(board.getBoolean("focus")).isFalse();
        assertThat(board.getList("lanes.kind")).containsExactly("OPEN", "PERSON");
    }

    @Test
    void invalidNameOnTheApi() {
        for (String name : List.of("CMS", "api", "halle 2")) {
            Api.asGeorg().queryParam("board", name).get("/api/board").then().statusCode(400)
                    .body("fields", hasKey("board"));
            Api.asGeorg().queryParam("board", name).get("/api/board/events").then().statusCode(400)
                    .body("fields", hasKey("board"));
        }
    }

    @Test
    void noBoardParameterMeansCms() {
        Api.createCard("Rechner", GEORG, "cms");
        Api.createCard("Zählerkasten", GEORG, "elektrik");

        JsonPath board = Api.board();

        assertThat(board.getString("board")).isEqualTo("cms");
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards.foreign"))
                .containsExactly(false, true);
    }

    @Test
    void cardsOfOtherBoardsBelow() {
        Api.createCard("A", GEORG, "elektrik");
        Api.createCard("B", GEORG, "cms");
        Api.createCard("C", GEORG, "elektrik");

        JsonPath board = Api.board("elektrik");

        assertThat(board.getBoolean("focus")).isTrue();
        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("A", "C", "B");
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards.foreign"))
                .containsExactly(false, false, true);
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards.board"))
                .containsExactly("elektrik", "elektrik", "cms");
    }

    @Test
    void offenHoldsOnlyTheCardsOfTheBoard() {
        Api.createCard("Leitung", null, "elektrik");
        Api.createCard("Drucker", null, "cms");

        assertThat(Api.titlesInLane(Api.board("elektrik"), null)).containsExactly("Leitung");
        assertThat(Api.titlesInLane(Api.board("cms"), null)).containsExactly("Drucker");
    }

    @Test
    void unassignedCardsOfOtherBoardsDoNotCount() {
        given().auth().oauth2(Tokens.sina()).contentType("application/json")
                .body(Map.of("text", "Drucker", "board", "cms")).post("/api/cards").then().statusCode(201);
        clock.advance(Duration.ofDays(8));
        JsonPath cms = Api.board("cms");
        assertThat(cms.getInt("overdueCardCount")).isEqualTo(1);
        assertThat(cms.getInt("unreadCardCount")).isEqualTo(1);

        JsonPath board = Api.board("elektrik");

        assertThat(board.getBoolean("focus")).isFalse();
        assertThat(Api.titlesInLane(board, null)).isEmpty();
        assertThat(board.getInt("lanes.find { it.kind == 'OPEN' }.openCardCount")).isZero();
        assertThat(board.getInt("overdueCardCount")).isZero();
        assertThat(board.getInt("unreadCardCount")).isZero();
    }

    @Test
    void kioskOffenHoldsOnlyTheCardsOfTheBoard() {
        Api.createCard("Leitung", null, "elektrik");
        Api.createCard("Drucker", null, "cms");
        Api.createCard("Rechner", SINA, "cms");

        JsonPath board = Api.asGeorg().queryParam("board", "cms").queryParam("kiosk", "1").get("/api/board").then()
                .statusCode(200).extract().jsonPath();

        assertThat(board.getList("lanes.username")).containsExactly(null, SINA);
        assertThat(Api.titlesInLane(board, null)).containsExactly("Drucker");
    }

    @Test
    void foreignCardMovedToOffenLeavesTheView() {
        long g = Api.createCard("Rechner", GEORG, "cms");
        Api.createCard("Leitung", null, "elektrik");

        JsonPath answer = Api.move(g, null, 0, "elektrik");

        assertThat(answer.getString("board")).isEqualTo("elektrik");
        assertThat(Api.titlesInLane(answer, null)).containsExactly("Leitung");
        assertThat(Api.titlesInLane(answer, GEORG)).isEmpty();
        Api.asGeorg().get("/api/cards/" + g).then().statusCode(200).body("board", equalTo("cms"))
                .body("assignee", nullValue());
        assertThat(Api.titlesInLane(Api.board("cms"), null)).containsExactly("Rechner");
    }

    @Test
    void laneWithoutCardsOfTheBoard() {
        Api.createCard("Anruf Lidl", SINA, "cms");
        Api.createCard("Zählerkasten", null, "elektrik");

        assertThat(Api.board("elektrik").getList("lanes.username")).doesNotContain(SINA);
    }

    @Test
    void ownLaneOnAnEmptyBoard() {
        Api.createCard("Rechner", GEORG, "cms");
        Api.createCard("Zählerkasten", GEORG, "elektrik");
        Api.createCard("Anruf Lidl", SINA, "cms");
        clock.advance(Duration.ofDays(8));

        JsonPath board = Api.board("georg");

        assertThat(board.getBoolean("focus")).isFalse();
        assertThat(board.getList("lanes.displayName")).containsExactly("Offen", "Georg Huber");
        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("Rechner", "Zählerkasten");
        assertThat(board.getList("lanes[1].cards.foreign")).containsExactly(true, true);
        assertThat(board.getInt("lanes[1].openCardCount")).isEqualTo(2);
        assertThat(board.getInt("overdueCardCount")).isEqualTo(2);
    }

    @Test
    void countsWithFocus() {
        Api.createCard("Alt cms", GEORG, "cms");
        Api.createCard("Alt elektrik", GEORG, "elektrik");
        clock.advance(Duration.ofDays(8));
        Api.createCard("Neu cms", GEORG, "cms");
        Api.createCard("Neu elektrik", GEORG, "elektrik");
        Api.createCard("Noch eine elektrik", GEORG, "elektrik");

        JsonPath board = Api.board("cms");

        assertThat(board.getInt("lanes.find { it.username == '" + GEORG + "' }.openCardCount")).isEqualTo(2);
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards")).hasSize(5);
        assertThat(board.getInt("overdueCardCount")).isEqualTo(1);
    }

    @Test
    void unreadCountWithFocusCountsOnlyTheBoard() {
        given().auth().oauth2(Tokens.sina()).contentType("application/json")
                .body(Map.of("text", "Von Sina cms", "assignee", GEORG)).post("/api/cards").then().statusCode(201);
        given().auth().oauth2(Tokens.sina()).contentType("application/json")
                .body(Map.of("text", "Von Sina elektrik", "assignee", GEORG, "board", "elektrik"))
                .post("/api/cards").then().statusCode(201);

        JsonPath board = Api.board("cms");

        assertThat(board.getInt("unreadCardCount")).isEqualTo(1);
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards.unread"))
                .containsExactly(true, true);
        assertThat(Api.board("georg").getInt("unreadCardCount")).isEqualTo(2);
    }

    @Test
    void reorderInABoardView() {
        Api.createCard("A", GEORG, "cms");
        Api.createCard("X", GEORG, "elektrik");
        long b = Api.createCard("B", GEORG, "cms");
        assertThat(Api.titlesInLane(Api.board("cms"), GEORG)).containsExactly("A", "B", "X");

        JsonPath answer = Api.move(b, GEORG, 0, "cms");

        assertThat(answer.getString("board")).isEqualTo("cms");
        assertThat(Api.titlesInLane(answer, GEORG)).containsExactly("B", "A", "X");
        assertThat(Api.titlesInLane(Api.board("elektrik"), GEORG)).containsExactly("X", "B", "A");
    }

    @Test
    void reorderDownwardsWithinTheGroup() {
        long a = Api.createCard("A", GEORG, "cms");
        Api.createCard("X", GEORG, "elektrik");
        Api.createCard("B", GEORG, "cms");
        Api.createCard("C", GEORG, "cms");

        assertThat(Api.titlesInLane(Api.move(a, GEORG, 1, "cms"), GEORG)).containsExactly("B", "A", "C", "X");
        assertThat(Api.titlesInLane(Api.move(a, GEORG, 3, "cms"), GEORG)).containsExactly("B", "C", "A", "X");
        assertThat(Api.titlesInLane(Api.board("elektrik"), GEORG)).containsExactly("X", "B", "C", "A");
    }

    @Test
    void foreignCardStaysBelow() {
        Api.createCard("A", GEORG, "cms");
        Api.createCard("B", GEORG, "cms");
        long x = Api.createCard("X", GEORG, "elektrik");

        assertThat(Api.titlesInLane(Api.move(x, GEORG, 0, "cms"), GEORG)).containsExactly("A", "B", "X");
    }

    @Test
    void foreignCardsReorderAmongThemselves() {
        Api.createCard("A", GEORG, "cms");
        Api.createCard("X", GEORG, "elektrik");
        long y = Api.createCard("Y", GEORG, "elite");

        assertThat(Api.titlesInLane(Api.move(y, GEORG, 0, "cms"), GEORG)).containsExactly("A", "Y", "X");
        assertThat(Api.titlesInLane(Api.board("elite"), GEORG)).containsExactly("Y", "A", "X");
    }

    @Test
    void moveIntoAnotherLaneFromAForeignView() {
        long x = Api.createCard("X", null, "elektrik");
        Api.createCard("S", SINA, "cms");

        JsonPath answer = Api.move(x, SINA, 0, "cms");

        assertThat(Api.titlesInLane(answer, SINA)).containsExactly("S", "X");
        Api.asGeorg().get("/api/cards/" + x).then().body("board", equalTo("elektrik"));
    }

    @Test
    void moveWithoutBoardRefersToTheCardsOwnBoard() {
        Api.createCard("A", GEORG, "cms");
        Api.createCard("X", GEORG, "elektrik");
        long y = Api.createCard("Y", GEORG, "elektrik");

        JsonPath answer = Api.move(y, GEORG, 0);

        assertThat(answer.getString("board")).isEqualTo("elektrik");
        assertThat(Api.titlesInLane(answer, GEORG)).containsExactly("Y", "X", "A");
    }

    @Test
    void moveWithInvalidBoard() {
        long id = Api.createCard("A", GEORG, "cms");

        Api.asGeorg().body(Map.of("assignee", GEORG, "position", 0, "board", "CMS"))
                .post("/api/cards/" + id + "/move").then().statusCode(400).body("fields", hasKey("board"));
    }
}
