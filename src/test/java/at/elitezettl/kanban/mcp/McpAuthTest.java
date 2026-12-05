package at.elitezettl.kanban.mcp;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Tokens;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;

/**
 * {@code /mcp} needs the same token as {@code /api}; the resource metadata that leads MCP clients to Keycloak is open.
 */
@QuarkusTest
class McpAuthTest {

    private static final String INITIALIZE = """
            {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18",
             "capabilities": {}, "clientInfo": {"name": "test", "version": "1"}}}""";

    @Test
    void initializeWithoutTokenPointsToTheResourceMetadata() {
        given().contentType(ContentType.JSON).accept("application/json, text/event-stream").body(INITIALIZE)
                .post("/mcp").then().statusCode(401)
                .header("WWW-Authenticate", containsString("resource_metadata="))
                .header("WWW-Authenticate", containsString("/.well-known/oauth-protected-resource"));
    }

    @Test
    void expiredTokenIsUnauthorized() {
        given().auth().oauth2(Tokens.expired()).contentType(ContentType.JSON)
                .accept("application/json, text/event-stream").body(INITIALIZE).post("/mcp").then().statusCode(401);
    }

    @Test
    void tokenForAnotherAudienceIsUnauthorized() {
        given().auth().oauth2(Tokens.forAudience("elite-wiki")).contentType(ContentType.JSON)
                .accept("application/json, text/event-stream").body(INITIALIZE).post("/mcp").then().statusCode(401);
    }

    @Test
    void legacySseEndpointNeedsAToken() {
        given().get("/mcp/sse").then().statusCode(401);
    }

    @Test
    void resourceMetadataIsReadableWithoutToken() {
        for (String path : new String[] { ProtectedResourceMetadata.ROOT_PATH, ProtectedResourceMetadata.MCP_PATH }) {
            given().get(path).then().statusCode(200)
                    .contentType(ContentType.JSON)
                    .body("resource", equalTo("https://kanban.elite-zettl.at/mcp"))
                    .body("authorization_servers", contains(Tokens.ISSUER))
                    .body("scopes_supported", contains("openid", "offline_access"));
        }
    }

    @Test
    void signedInClientIsInitialized() {
        McpAssured.McpStreamableTestClient client = McpAssured.newStreamableClient()
                .setBearerToken(Tokens.georg()).build().connect();
        try {
            assertThat(client.initResult().serverName()).isEqualTo("cms-kanban");
            assertThat(client.initResult().instructions()).isNotBlank();
        } finally {
            client.disconnect();
        }
    }
}
