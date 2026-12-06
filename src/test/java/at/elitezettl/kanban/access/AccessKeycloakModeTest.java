package at.elitezettl.kanban.access;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Keycloak mode (the default): {@code GET /api/access} names the realm, the people endpoints refuse, and
 * {@code X-Kanban-Person} changes nothing.
 */
@QuarkusTest
class AccessKeycloakModeTest {

    @Inject
    TestData testData;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void accessWithoutTokenNamesTheRealm() {
        given().get("/api/access").then().statusCode(200)
                .body("mode", equalTo("keycloak"))
                .body("oidcUrl", equalTo(Tokens.ISSUER))
                .body("clientId", equalTo("cms-kanban"))
                .body("defaultLanguage", equalTo("de"))
                .body("defaultBoard", equalTo("cms"));
    }

    @Test
    void boardWithoutTokenIsUnauthorized() {
        given().get("/api/board").then().statusCode(401);
    }

    @Test
    void peopleEndpointsRefuse() {
        Api.asGeorg().body(Map.of("displayName", "Lena Gruber")).post("/api/people").then().statusCode(409)
                .body("message", containsString("Keycloak"));
        Api.asGeorg().body(Map.of("displayName", "Anna Huber")).patch("/api/people/" + FakeKeycloakUsers.ANNA)
                .then().statusCode(409);
        Api.asGeorg().delete("/api/people/" + FakeKeycloakUsers.ANNA).then().statusCode(409);
        Api.asGeorg().get("/api/lanes").then().body("find { it.username == '" + FakeKeycloakUsers.ANNA
                + "' }.displayName", equalTo("Anna Berger"));
    }

    @Test
    void peopleEndpointsNeedAToken() {
        given().contentType(ContentType.JSON).body(Map.of("displayName", "X")).post("/api/people").then()
                .statusCode(401);
    }

    @Test
    void personHeaderIsIgnored() {
        Api.asGeorg().header("X-Kanban-Person", FakeKeycloakUsers.ANNA).get("/api/me").then()
                .body("username", equalTo(FakeKeycloakUsers.GEORG));
        Api.asGeorg().header("X-Kanban-Person", FakeKeycloakUsers.ANNA).body(Map.of("text", "Drucker"))
                .post("/api/cards").then().statusCode(201).body("createdBy", equalTo(FakeKeycloakUsers.GEORG));
    }
}
