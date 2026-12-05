package at.elitezettl.kanban.mcp;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.TestData;
import io.quarkiverse.mcp.server.TextContent;
import io.quarkiverse.mcp.server.ToolResponse;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * MCP in open mode: no token, no OAuth step, person tools that work, and anonymous writes.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class OpenModeToolsTest {

    private static final String INITIALIZE = """
            {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18",
             "capabilities": {}, "clientInfo": {"name": "test", "version": "1"}}}""";

    @Inject
    TestData testData;

    private McpAssured.McpStreamableTestClient client;

    @BeforeEach
    void reset() {
        testData.reset();
        client = McpAssured.newStreamableClient().build().connect();
    }

    @AfterEach
    void disconnect() {
        client.disconnect();
    }

    @Test
    void initializeWithoutToken() {
        given().contentType(ContentType.JSON).accept("application/json, text/event-stream").body(INITIALIZE)
                .post("/mcp").then().statusCode(200);
        given().get(ProtectedResourceMetadata.ROOT_PATH).then().statusCode(404);
    }

    @Test
    void instructionsExplainThePersonTools() {
        assertThat(client.initResult().instructions()).contains("list_lanes", "without sign-in", "add_person",
                "ask whether to add them", "remove_person");
    }

    @Test
    void llmAddsAMissingPersonAndAssignsACard() {
        JsonPath person = success(call("add_person", Map.of("displayName", "Lena Gruber")));
        assertThat(person.getString("username")).isEqualTo("lena-gruber");

        JsonPath card = success(call("create_card", Map.of("text", "Drucker Büro 3", "assignee", "lena-gruber",
                "board", "cms")));

        assertThat(card.getString("assignee")).isEqualTo("lena-gruber");
        assertThat(card.getString("createdBy")).isNull();
    }

    @Test
    void renameAndRemove() {
        assertThat(success(call("rename_person", Map.of("username", TestData.ANNA, "displayName", "Anna Huber")))
                .getString("displayName")).isEqualTo("Anna Huber");

        success(call("remove_person", Map.of("username", TestData.ANNA)));

        List<String> active = success(call("list_lanes", Map.of())).getList("lanes.username");
        assertThat(active).doesNotContain(TestData.ANNA);
    }

    @Test
    void nameTakenIsAToolError() {
        ToolResponse response = call("add_person", Map.of("displayName", "Anna Berger"));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("exists already");
    }

    @Test
    void personalBoardNeedsASignedInPerson() {
        for (String tool : List.of("get_my_board", "place_my_card")) {
            ToolResponse response = call(tool, tool.equals("get_my_board") ? Map.of()
                    : Map.of("id", 1, "lane", "Wartet"));

            assertThat(response.isError()).isTrue();
            assertThat(text(response)).contains("personal board needs a signed-in person");
        }
    }

    private ToolResponse call(String tool, Map<String, Object> arguments) {
        ToolResponse[] result = new ToolResponse[1];
        client.when().toolsCall(tool, arguments, response -> result[0] = response).thenAssertResults();
        return result[0];
    }

    private static JsonPath success(ToolResponse response) {
        assertThat(response.isError()).as(() -> text(response)).isFalse();
        return JsonPath.from(text(response));
    }

    private static String text(ToolResponse response) {
        return ((TextContent) response.content().get(0)).text();
    }
}
