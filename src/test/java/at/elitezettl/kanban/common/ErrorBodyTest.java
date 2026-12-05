package at.elitezettl.kanban.common;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class ErrorBodyTest {

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void emptyTextIsAValidationError() {
        Api.asGeorg().body(Map.of("text", "")).post("/api/cards").then()
                .statusCode(400)
                .body("status", equalTo(400))
                .body("message", notNullValue())
                .body("fields", hasKey("text"));
    }

    @Test
    void blankTextIsAValidationError() {
        Api.asGeorg().body(Map.of("text", "  \n  ")).post("/api/cards").then()
                .statusCode(400)
                .body("fields", hasKey("text"));
    }

    @Test
    void tooLongTextIsAValidationError() {
        Api.asGeorg().body(Map.of("text", "x".repeat(100001))).post("/api/cards").then()
                .statusCode(400)
                .body("fields", hasKey("text"));
    }

    @Test
    void removedStaleAfterDaysNamesTheField() {
        Api.asGeorg().body(Map.of("text", "Rechner", "staleAfterDays", 7)).post("/api/cards").then()
                .statusCode(400)
                .body("fields", hasKey("staleAfterDays"));
    }

    @Test
    void malformedJsonIsABadRequest() {
        Api.asGeorg().body("{\"text\": ").post("/api/cards").then()
                .statusCode(400)
                .body("status", equalTo(400))
                .body("message", notNullValue());
    }

    @Test
    void unknownCardIsNotFound() {
        Api.asGeorg().get("/api/cards/999999").then()
                .statusCode(404)
                .body("status", equalTo(404))
                .body("message", notNullValue())
                .body("fields", nullValue());
    }

    @Test
    void finishingADoneCardIsAConflict() {
        long id = Api.createCard("Rechner", null);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);

        Api.asGeorg().post("/api/cards/" + id + "/done").then()
                .statusCode(409)
                .body("status", equalTo(409))
                .body("message", notNullValue());
    }

    @Test
    void unreachableKeycloakIsServiceUnavailable() {
        keycloak.setUnreachable(true);

        Api.asGeorg().post("/api/lanes/sync").then()
                .statusCode(503)
                .body("status", equalTo(503))
                .body("message", notNullValue());
    }
}
