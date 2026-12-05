package at.elitezettl.kanban.board;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * Role-protected boards over REST: setting the role, invisibility for callers without it on every endpoint, counts per
 * caller, the assignee check, and protection that outlives a board delete.
 */
@QuarkusTest
class BoardAccessTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String SINA = FakeKeycloakUsers.SINA;
    private static final String ANNA = FakeKeycloakUsers.ANNA;
    private static final String ACCOUNTING = "accounting";

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
        keycloak.setRoleMembers(ACCOUNTING, GEORG, ANNA);
    }

    /** Georg, administrator and holder of {@code accounting}. */
    private static RequestSpecification asHolder() {
        return given().auth().oauth2(Tokens.withBoardRoles(GEORG, "Georg Huber", "admin", ACCOUNTING))
                .contentType(ContentType.JSON);
    }

    /** Sina, without client roles. */
    private static RequestSpecification asSina() {
        return given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON);
    }

    private static void protect(String board) {
        asHolder().body(Map.of("role", ACCOUNTING)).put("/api/boards/" + board + "/access").then().statusCode(200);
    }

    private static long createCard(RequestSpecification as, String text, String assignee, String board) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("assignee", assignee);
        body.put("board", board);
        return as.body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }

    @Test
    void meListsTheBoardRoles() {
        asHolder().get("/api/me").then().statusCode(200).body("boardRoles", contains(ACCOUNTING, "admin"));
        asSina().get("/api/me").then().statusCode(200).body("boardRoles", empty());
    }

    @Test
    void publicBoardHasNoRole() {
        asSina().get("/api/boards/elektrik/access").then().statusCode(200)
                .body("board", equalTo("elektrik"))
                .body("role", nullValue())
                .body("members", empty());
    }

    @Test
    void newBoardIsProtectedAndStored() {
        asHolder().body(Map.of("role", ACCOUNTING)).put("/api/boards/accounting/access").then().statusCode(200)
                .body("role", equalTo(ACCOUNTING))
                .body("members", contains(ANNA, GEORG));

        JsonPath holderList = asHolder().get("/api/boards").then().statusCode(200).extract().jsonPath();
        assertThat(holderList.getList("name")).containsExactly(ACCOUNTING, "cms");
        assertThat(holderList.getList("role")).containsExactly(ACCOUNTING, null);
        assertThat(asSina().get("/api/boards").jsonPath().getList("name")).containsExactly("cms");
        asSina().get("/api/boards/accounting/access").then().statusCode(404);
    }

    @Test
    void roleTheCallerDoesNotHoldIsRefused() {
        asHolder().body(Map.of("role", "hr")).put("/api/boards/personal/access").then().statusCode(400)
                .body("fields", hasKey("role"));

        asHolder().get("/api/boards/personal/access").then().statusCode(200).body("role", nullValue());
    }

    @Test
    void boardWithCardsIsProtected() {
        long open = createCard(asHolder(), "Zählerkasten", ANNA, "elektrik");
        long done = createCard(asHolder(), "Sicherung", null, "elektrik");
        asHolder().post("/api/cards/" + done + "/done").then().statusCode(200);

        asHolder().body(Map.of("role", ACCOUNTING)).put("/api/boards/elektrik/access").then().statusCode(200)
                .body("role", equalTo(ACCOUNTING));

        asHolder().get("/api/cards/" + open).then().statusCode(200).body("board", equalTo("elektrik"))
                .body("assignee", equalTo(ANNA));
        asHolder().get("/api/cards/" + done).then().statusCode(200).body("board", equalTo("elektrik"));
        asSina().get("/api/boards/elektrik/access").then().statusCode(404);
    }

    @Test
    void assigneeWithoutTheRoleLosesTheCard() {
        long hidden = createCard(asHolder(), "Zählerkasten", SINA, "elektrik");
        createCard(asHolder(), "Drucker", SINA, "cms");

        protect("elektrik");

        asSina().queryParam("board", "elektrik").get("/api/board").then().statusCode(404);
        JsonPath cms = asSina().queryParam("board", "cms").get("/api/board").then().statusCode(200).extract()
                .jsonPath();
        assertThat(cms.getList("lanes.find { it.username == '" + SINA + "' }.cards.title"))
                .containsExactly("Drucker");
        JsonPath personal = asSina().get("/api/me/board").then().statusCode(200).extract().jsonPath();
        assertThat(personal.getList("lanes.cards.flatten().title")).containsExactly("Drucker");
        asSina().get("/api/cards/" + hidden).then().statusCode(404);

        asHolder().get("/api/cards/" + hidden).then().statusCode(200).body("assignee", equalTo(SINA));
        JsonPath holderView = asHolder().queryParam("board", "elektrik").get("/api/board").jsonPath();
        assertThat(holderView.getList("lanes.find { it.username == '" + SINA + "' }.cards.title"))
                .contains("Zählerkasten");
    }

    @Test
    void invalidOrMissingRoleIsRefused() {
        asHolder().body(Map.of("role", "Buch Haltung")).put("/api/boards/accounting/access").then().statusCode(400)
                .body("fields", hasKey("role"));
        asHolder().body(Map.of()).put("/api/boards/accounting/access").then().statusCode(400)
                .body("fields", hasKey("role"));
        asHolder().body(Map.of("role", ACCOUNTING)).put("/api/boards/API/access").then().statusCode(400)
                .body("fields", hasKey("board"));
    }

    @Test
    void onlyHoldersChangeOrRemoveTheRole() {
        protect(ACCOUNTING);
        Map<String, Object> makePublic = new HashMap<>();
        makePublic.put("role", null);

        asSina().body(makePublic).put("/api/boards/accounting/access").then().statusCode(404);
        asHolder().body(makePublic).put("/api/boards/accounting/access").then().statusCode(200)
                .body("role", nullValue()).body("members", empty());

        assertThat(asSina().get("/api/boards").jsonPath().getList("name")).contains(ACCOUNTING);
    }

    @Test
    void protectedBoardIsInvisibleWithoutTheRole() {
        protect(ACCOUNTING);
        long open = createCard(asHolder(), "Rechnung prüfen", GEORG, ACCOUNTING);
        long done = createCard(asHolder(), "Mahnung", null, ACCOUNTING);
        asHolder().post("/api/cards/" + done + "/done").then().statusCode(200);
        createCard(asHolder(), "Drucker", GEORG, "cms");

        asSina().queryParam("board", ACCOUNTING).get("/api/board").then().statusCode(404)
                .body("fields", hasKey("board"));
        asSina().queryParam("board", ACCOUNTING).get("/api/cards").then().statusCode(404);
        assertThat(asSina().get("/api/cards").jsonPath().getList("title")).containsExactly("Drucker");
        assertThat(asSina().get("/api/cards/done").jsonPath().getInt("total")).isZero();
        for (long id : new long[] { open, done }) {
            asSina().get("/api/cards/" + id).then().statusCode(404);
            asSina().body(Map.of("text", "Weg")).patch("/api/cards/" + id).then().statusCode(404);
            asSina().post("/api/cards/" + id + "/read").then().statusCode(404);
            asSina().post("/api/cards/" + id + "/done").then().statusCode(404);
            asSina().post("/api/cards/" + id + "/reopen").then().statusCode(404);
            asSina().delete("/api/cards/" + id).then().statusCode(404);
        }
        Map<String, Object> toOffen = new HashMap<>();
        toOffen.put("assignee", null);
        asSina().body(toOffen).post("/api/cards/" + open + "/move").then().statusCode(404);
        asSina().body(Map.of("text", "Spion", "board", ACCOUNTING)).post("/api/cards").then().statusCode(404)
                .body("fields", hasKey("board"));
        asSina().put("/api/boards/accounting").then().statusCode(404);
        asSina().delete("/api/boards/accounting").then().statusCode(404);
        asSina().accept("text/event-stream").queryParam("board", ACCOUNTING).get("/api/board/events").then()
                .statusCode(404);

        asHolder().get("/api/cards/" + open).then().statusCode(200).body("title", equalTo("Rechnung prüfen"));
        assertThat(asHolder().get("/api/cards/done").jsonPath().getInt("total")).isEqualTo(1);
    }

    @Test
    void foreignCardsAndCountsFollowTheCaller() {
        protect(ACCOUNTING);
        createCard(asHolder(), "Drucker", GEORG, "cms");
        createCard(asHolder(), "Monitor", GEORG, "cms");
        createCard(asHolder(), "Rechnung", GEORG, ACCOUNTING);

        JsonPath sinaView = asSina().queryParam("board", "cms").get("/api/board").then().statusCode(200).extract()
                .jsonPath();
        assertThat(sinaView.getList("lanes.find { it.username == '" + GEORG + "' }.cards.title"))
                .containsExactly("Drucker", "Monitor");
        JsonPath holderView = asHolder().queryParam("board", "cms").get("/api/board").jsonPath();
        assertThat(holderView.getList("lanes.find { it.username == '" + GEORG + "' }.cards.title"))
                .containsExactly("Drucker", "Monitor", "Rechnung");

        assertThat(asSina().get("/api/lanes").jsonPath()
                .getInt("find { it.username == '" + GEORG + "' }.openCardCount")).isEqualTo(2);
        assertThat(asHolder().get("/api/lanes").jsonPath()
                .getInt("find { it.username == '" + GEORG + "' }.openCardCount")).isEqualTo(3);
    }

    @Test
    void kioskLeavesOutOtherProtectedBoards() {
        protect(ACCOUNTING);
        createCard(asHolder(), "Drucker", GEORG, "cms");
        createCard(asHolder(), "Rechnung", GEORG, ACCOUNTING);

        JsonPath cms = asHolder().queryParam("board", "cms").queryParam("kiosk", "1").get("/api/board").jsonPath();
        assertThat(cms.getList("lanes.find { it.username == '" + GEORG + "' }.cards.title"))
                .containsExactly("Drucker");
        JsonPath accounting = asHolder().queryParam("board", ACCOUNTING).queryParam("kiosk", "1").get("/api/board")
                .jsonPath();
        assertThat(accounting.getList("lanes.find { it.username == '" + GEORG + "' }.cards.title"))
                .containsExactly("Rechnung", "Drucker");
    }

    @Test
    void cardsGoOnlyToRoleHolders() {
        protect(ACCOUNTING);

        createCard(asHolder(), "Belege", ANNA, ACCOUNTING);
        asHolder().body(Map.of("text", "Belege", "assignee", SINA, "board", ACCOUNTING)).post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("assignee"));

        long id = createCard(asHolder(), "Kassabuch", null, ACCOUNTING);
        asHolder().body(Map.of("assignee", SINA)).post("/api/cards/" + id + "/move").then().statusCode(400)
                .body("fields", hasKey("assignee"));
        asHolder().body(Map.of("assignee", SINA)).patch("/api/cards/" + id).then().statusCode(400)
                .body("fields", hasKey("assignee"));
        asHolder().body(Map.of("assignee", ANNA)).patch("/api/cards/" + id).then().statusCode(200)
                .body("assignee", equalTo(ANNA));
        assertThat(asHolder().get("/api/cards/" + id).jsonPath().getString("assignee")).isEqualTo(ANNA);
    }

    @Test
    void protectionOutlivesABoardDelete() {
        protect(ACCOUNTING);
        long id = createCard(asHolder(), "Jahresabschluss", null, ACCOUNTING);
        asHolder().post("/api/cards/" + id + "/done").then().statusCode(200);

        asHolder().delete("/api/boards/accounting").then().statusCode(204);
        asSina().get("/api/cards/" + id).then().statusCode(404);
        asSina().body(Map.of("text", "Spion", "board", ACCOUNTING)).post("/api/cards").then().statusCode(404);

        createCard(asHolder(), "Neues Jahr", null, ACCOUNTING);
        List<Map<String, Object>> boards = asHolder().get("/api/boards").jsonPath().getList("");
        assertThat(boards).filteredOn(board -> ACCOUNTING.equals(board.get("name")))
                .singleElement().satisfies(board -> assertThat(board.get("role")).isEqualTo(ACCOUNTING));
    }

    @Test
    void personalBoardHidesCardsOfALostRole() {
        keycloak.setRoleMembers(ACCOUNTING, GEORG, SINA);
        protect(ACCOUNTING);
        createCard(asHolder(), "Belege", SINA, ACCOUNTING);
        createCard(asHolder(), "Drucker", SINA, "cms");

        JsonPath board = asSina().get("/api/me/board").then().statusCode(200).extract().jsonPath();

        assertThat(board.getList("lanes.cards.flatten().title")).containsExactly("Drucker");
        assertThat(board.getList("boards")).containsExactly("cms");
    }
}
