package at.elitezettl.kanban.mcp;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkiverse.mcp.server.TextContent;
import io.quarkiverse.mcp.server.ToolResponse;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * The personal board tools {@code get_my_board} and {@code place_my_card}.
 */
@QuarkusTest
class PersonalToolsTest {

    private static final String ANNA = FakeKeycloakUsers.ANNA;

    @Inject
    TestData testData;

    private McpAssured.McpStreamableTestClient client;

    @BeforeEach
    void reset() {
        testData.reset();
        client = McpAssured.newStreamableClient().setBearerToken(anna()).build().connect();
    }

    @AfterEach
    void disconnect() {
        client.disconnect();
    }

    @Test
    void instructionsMentionThePersonalBoard() {
        assertThat(client.initResult().instructions()).contains("get_my_board", "place_my_card", "My lanes",
                "never changes the team board");
    }

    @Test
    void moveToWartet() {
        long id = Api.createCard("Lidl", ANNA);
        given().auth().oauth2(anna()).header("Accept-Language", "de").get("/api/me/board").then().statusCode(200);

        JsonPath result = success(call("place_my_card", Map.of("id", id, "lane", "wartet")));

        assertThat(result.getList("lanes.find { it.name == 'Wartet' }.cards.id", Long.class)).containsExactly(id);
        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getString("personalLane")).isEqualTo("Wartet");
    }

    @Test
    void unknownLaneListsTheLanes() {
        long id = Api.createCard("Lidl", ANNA);
        given().auth().oauth2(anna()).header("Accept-Language", "de").get("/api/me/board").then().statusCode(200);

        ToolResponse response = call("place_my_card", Map.of("id", id, "lane", "Später"));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("Eingang", "In Arbeit", "Wartet");
    }

    @Test
    void getMyBoardWithFilter() {
        Api.createCard("Lidl", ANNA, "cms");
        Api.createCard("Zähler", ANNA, "elektrik");

        JsonPath board = success(call("get_my_board", Map.of("board", "elektrik")));

        assertThat(board.getList("lanes[0].cards.title")).containsExactly("Zähler");
        assertThat(success(call("get_my_board", Map.of())).getList("lanes[0].cards.title")).hasSize(2);
    }

    private ToolResponse call(String tool, Map<String, Object> arguments) {
        ToolResponse[] result = new ToolResponse[1];
        client.when().toolsCall(tool, arguments, response -> result[0] = response).thenAssertResults();
        return result[0];
    }

    private static JsonPath success(ToolResponse response) {
        assertThat(response.isError()).as(text(response)).isFalse();
        return new JsonPath(text(response));
    }

    private static String text(ToolResponse response) {
        List<?> content = response.content();
        assertThat(content).hasSize(1);
        return ((TextContent) content.get(0)).text();
    }

    private static String anna() {
        return Tokens.of(ANNA, "Anna Berger", Duration.ofMinutes(5));
    }
}
