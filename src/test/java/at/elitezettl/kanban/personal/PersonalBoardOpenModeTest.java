package at.elitezettl.kanban.personal;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * The personal board in open mode: a chosen person has one, an anonymous caller gets 409 everywhere.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class PersonalBoardOpenModeTest {

    private static final String PERSON = "X-Kanban-Person";

    @Inject
    TestData testData;

    @Inject
    PersonalLaneRepository lanes;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void anonymousCallerGets409Everywhere() {
        given().get("/api/me/board").then().statusCode(409);
        given().get("/api/me/board/events").then().statusCode(409);
        given().contentType(ContentType.JSON).body(Map.of("name", "Heute")).post("/api/me/lanes").then()
                .statusCode(409);
        given().contentType(ContentType.JSON).body(Map.of("name", "Heute")).patch("/api/me/lanes/1").then()
                .statusCode(409);
        given().delete("/api/me/lanes/1").then().statusCode(409);
        given().contentType(ContentType.JSON).body(Map.of("laneId", 1)).post("/api/me/cards/1/place").then()
                .statusCode(409);

        assertThat(io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> lanes.count())).isZero();
    }

    @Test
    void chosenPersonHasAPersonalBoard() {
        long id = given().header(PERSON, TestData.ANNA).contentType(ContentType.JSON)
                .body(Map.of("text", "Lidl", "assignee", TestData.ANNA)).post("/api/cards").then().statusCode(201)
                .extract().jsonPath().getLong("id");

        var board = given().header(PERSON, TestData.ANNA).header("Accept-Language", "de").get("/api/me/board")
                .then().statusCode(200).extract().jsonPath();

        assertThat(board.getList("lanes.name")).containsExactly("Eingang", "In Arbeit", "Wartet");
        assertThat(board.getList("lanes[0].cards.id", Long.class)).containsExactly(id);
        assertThat(given().get("/api/cards/" + id).jsonPath().getString("personalLane")).isEqualTo("Eingang");
    }
}
