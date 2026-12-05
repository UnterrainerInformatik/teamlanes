package at.elitezettl.kanban.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
 * The MCP tools apply the same board access as the REST API, and set_board_access protects a board, with or
 * without cards.
 */
@QuarkusTest
class BoardAccessToolsTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String HOLDER = Tokens.withBoardRoles(GEORG, "Georg Huber", "accounting");

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    private McpAssured.McpStreamableTestClient holder;
    private McpAssured.McpStreamableTestClient sina;

    @BeforeEach
    void reset() {
        testData.reset();
        keycloak.setRoleMembers("accounting", GEORG);
        holder = McpAssured.newStreamableClient().setBearerToken(HOLDER).build().connect();
        sina = McpAssured.newStreamableClient().setBearerToken(Tokens.sina()).build().connect();
    }

    @AfterEach
    void disconnect() {
        holder.disconnect();
        sina.disconnect();
    }

    private static ToolResponse call(McpAssured.McpStreamableTestClient client, String tool,
            Map<String, Object> arguments) {
        ToolResponse[] result = new ToolResponse[1];
        client.when().toolsCall(tool, arguments, response -> result[0] = response).thenAssertResults();
        return result[0];
    }

    private static String text(ToolResponse response) {
        List<?> content = response.content();
        assertThat(content).hasSize(1);
        return ((TextContent) content.get(0)).text();
    }

    private long protectAndCreate() {
        ToolResponse protect = call(holder, "set_board_access", Map.of("board", "accounting", "role", "accounting"));
        assertThat(protect.isError()).isFalse();
        assertThat(JsonPath.from(text(protect)).getString("role")).isEqualTo("accounting");
        ToolResponse created = call(holder, "create_card", Map.of("text", "Rechnung", "assignee", GEORG, "board",
                "accounting"));
        assertThat(created.isError()).isFalse();
        return JsonPath.from(text(created)).getLong("id");
    }

    @Test
    void protectedBoardIsHiddenFromTheLlmWithoutTheRole() {
        long id = protectAndCreate();

        JsonPath holderLanes = JsonPath.from(text(call(holder, "list_lanes", Map.of())));
        assertThat(holderLanes.getList("boards.name")).containsExactly("accounting", "cms");
        assertThat(holderLanes.getList("boards.role")).containsExactly("accounting", null);
        JsonPath sinaLanes = JsonPath.from(text(call(sina, "list_lanes", Map.of())));
        assertThat(sinaLanes.getList("boards.name")).containsExactly("cms");
        assertThat(sinaLanes.getInt("lanes.find { it.username == '" + GEORG + "' }.openCardCount")).isZero();

        assertThat(call(sina, "get_card", Map.of("id", id)).isError()).isTrue();
        assertThat(call(sina, "finish_card", Map.of("id", id)).isError()).isTrue();
        assertThat(call(sina, "update_card", Map.of("id", id, "text", "Weg")).isError()).isTrue();
        assertThat(call(sina, "list_cards", Map.of("board", "accounting")).isError()).isTrue();
        assertThat(JsonPath.from(text(call(sina, "list_cards", Map.of()))).getList("id")).isEmpty();
        ToolResponse create = call(sina, "create_card", Map.of("text", "Spion", "board", "accounting"));
        assertThat(create.isError()).isTrue();
        assertThat(text(create)).contains("There is no board 'accounting'");
    }

    @Test
    void boardWithCardsIsProtected() {
        call(holder, "create_card", Map.of("text", "Drucker", "board", "cms"));

        ToolResponse response = call(holder, "set_board_access", Map.of("board", "cms", "role", "accounting"));

        assertThat(response.isError()).isFalse();
        assertThat(JsonPath.from(text(response)).getString("role")).isEqualTo("accounting");
    }

    @Test
    void emptyRoleMakesTheBoardPublic() {
        protectAndCreate();

        ToolResponse response = call(holder, "set_board_access", Map.of("board", "accounting", "role", ""));

        assertThat(JsonPath.from(text(response)).getString("role")).isNull();
        assertThat(JsonPath.from(text(call(sina, "list_lanes", Map.of()))).getList("boards.name"))
                .contains("accounting");
    }

    @Test
    void instructionsTellNotToGuessAnotherBoard() {
        assertThat(holder.initResult().instructions()).contains("protected by a role", "do not guess",
                "set_board_access");
    }
}
