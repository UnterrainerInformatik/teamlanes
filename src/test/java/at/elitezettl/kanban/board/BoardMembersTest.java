package at.elitezettl.kanban.board;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * The holders of a board's role come from Keycloak, are refreshed with the lane sync and count a secondary account
 * for its person.
 */
@QuarkusTest
class BoardMembersTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String ANNA = FakeKeycloakUsers.ANNA;

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneSync laneSync;

    @BeforeEach
    void reset() {
        testData.reset();
        keycloak.setRoleMembers("accounting", GEORG);
        asHolder().body(Map.of("role", "accounting")).put("/api/boards/accounting/access").then().statusCode(200);
    }

    private static RequestSpecification asHolder() {
        return given().auth().oauth2(Tokens.withBoardRoles(GEORG, "Georg Huber", "accounting"))
                .contentType(ContentType.JSON);
    }

    @Test
    void laneSyncRefreshesTheHolders() {
        asHolder().get("/api/boards/accounting/access").then().statusCode(200).body("members", contains(GEORG));

        keycloak.setRoleMembers("accounting", GEORG, ANNA);
        laneSync.sync();

        asHolder().get("/api/boards/accounting/access").then().statusCode(200).body("members", contains(ANNA, GEORG));
        asHolder().body(Map.of("text", "Belege", "assignee", ANNA, "board", "accounting")).post("/api/cards").then()
                .statusCode(201);
    }

    @Test
    void secondaryAccountCountsForItsPerson() {
        keycloak.put(new KeycloakUser("kc-hubercms", "hubercms", "Georg", "Huber", "georg@example.org", true));
        keycloak.setRoleMembers("accounting", "hubercms");
        laneSync.sync();

        asHolder().get("/api/boards/accounting/access").then().statusCode(200).body("members", contains(GEORG));
    }

    @Test
    void unreachableKeycloakKeepsTheHolders() {
        keycloak.setUnreachable(true);
        try {
            laneSync.sync();
        } catch (RuntimeException e) {
            // 503, lanes unchanged
        }

        asHolder().get("/api/boards/accounting/access").then().statusCode(200).body("members", contains(GEORG));
    }

    @Test
    void publicBoardHasNoMembers() {
        asHolder().get("/api/boards/cms/access").then().statusCode(200).body("members", empty());
    }
}
