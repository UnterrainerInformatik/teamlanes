package at.elitezettl.kanban.board;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Open mode has no roles: protection cannot be set, and boards protected earlier are hidden from everybody.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class BoardAccessOpenModeTest {

    @Inject
    TestData testData;

    @Inject
    BoardAccessRepository accessRepository;

    @Inject
    BoardRepository boards;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void protectionCannotBeSet() {
        given().contentType(ContentType.JSON).body(Map.of("role", "cms")).put("/api/boards/team/access").then()
                .statusCode(409);

        given().get("/api/boards/team/access").then().statusCode(200).body("role", nullValue())
                .body("members", empty());
        given().get("/api/me").then().statusCode(200).body("boardRoles", empty());
    }

    @Test
    void boardProtectedEarlierIsHiddenFromEverybody() {
        QuarkusTransaction.requiringNew().run(() -> {
            boards.ensure("accounting", BoardRepository.SYSTEM);
            BoardAccessEntity access = new BoardAccessEntity();
            access.board = "accounting";
            access.role = "accounting";
            accessRepository.persist(access);
        });

        assertThat(given().get("/api/boards").jsonPath().getList("name")).containsExactly("cms");
        given().queryParam("board", "accounting").get("/api/board").then().statusCode(404);
        given().get("/api/boards/accounting/access").then().statusCode(404);
    }
}
