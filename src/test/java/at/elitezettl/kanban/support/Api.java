package at.elitezettl.kanban.support;

import static io.restassured.RestAssured.given;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;

/**
 * Short REST calls as Georg for test set-up.
 */
public final class Api {

    private Api() {
    }

    public static RequestSpecification asGeorg() {
        return given().auth().oauth2(Tokens.georg()).contentType(ContentType.JSON);
    }

    /** Creates a card on board cms and returns its id. */
    public static long createCard(String text, String assignee) {
        return createCard(text, assignee, null);
    }

    /** Creates a card on {@code board} ({@code null}: no board in the request) and returns its id. */
    public static long createCard(String text, String assignee, String board) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("assignee", assignee);
        if (board != null) {
            body.put("board", board);
        }
        return asGeorg().body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }

    public static JsonPath move(long id, String assignee, Integer position) {
        Map<String, Object> body = new HashMap<>();
        body.put("assignee", assignee);
        if (position != null) {
            body.put("position", position);
        }
        return asGeorg().body(body).post("/api/cards/" + id + "/move").then().statusCode(200).extract().jsonPath();
    }

    /** Moves a card at a position of the view of {@code board}. */
    public static JsonPath move(long id, String assignee, Integer position, String board) {
        Map<String, Object> body = new HashMap<>();
        body.put("assignee", assignee);
        body.put("position", position);
        body.put("board", board);
        return asGeorg().body(body).post("/api/cards/" + id + "/move").then().statusCode(200).extract().jsonPath();
    }

    public static JsonPath board() {
        return asGeorg().get("/api/board").then().statusCode(200).extract().jsonPath();
    }

    /** Georg's view of {@code board}. */
    public static JsonPath board(String board) {
        return asGeorg().queryParam("board", board).get("/api/board").then().statusCode(200).extract().jsonPath();
    }

    /** Titles of the open cards of one lane on the board ({@code null} = Offen), top to bottom. */
    public static List<String> titlesInLane(JsonPath board, String username) {
        String lane = username == null ? "lanes.find { it.kind == 'OPEN' }"
                : "lanes.find { it.username == '" + username + "' }";
        List<String> titles = board.getList(lane + ".cards.title");
        return titles == null ? List.of() : titles;
    }
}
