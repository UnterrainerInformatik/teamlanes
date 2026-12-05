package at.elitezettl.kanban.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Year;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class AuditTest {

    @Inject
    TestData testData;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void auditFieldsComeFromTheTokenAndIgnoreTheBody() {
        JsonPath card = Api.asGeorg()
                .body(Map.of("text", "Rechner einrichten", "createdBy", "someone-else", "createdByName", "Someone",
                        "updatedBy", "someone-else", "createdAt", "2000-01-01T00:00:00Z", "done", true))
                .post("/api/cards").then().statusCode(201).extract().jsonPath();

        assertThat(card.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(card.getString("createdByName")).isEqualTo("Georg Huber");
        assertThat(card.getString("updatedBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(card.getString("createdAt")).startsWith(String.valueOf(Year.now().getValue()));
        assertThat(card.getBoolean("done")).isFalse();
    }

    @Test
    void anEditByAnotherUserUpdatesUpdatedByOnly() {
        long id = Api.createCard("Rechner einrichten", null);

        JsonPath card = RestAssured.given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON)
                .body(Map.of("text", "Rechner Sabrina einrichten", "updatedBy", "nobody"))
                .patch("/api/cards/" + id).then().statusCode(200).extract().jsonPath();

        assertThat(card.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(card.getString("updatedBy")).isEqualTo(FakeKeycloakUsers.SINA);
    }
}
