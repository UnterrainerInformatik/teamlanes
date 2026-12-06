package at.elitezettl.kanban.board;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** {@code KANBAN_DEFAULT_BOARD=dahoam}: the configured board takes the place of {@code cms} everywhere. */
@QuarkusTest
@TestProfile(DahoamBoardProfile.class)
class ConfiguredDefaultBoardTest {

    @Inject
    TestData testData;

    @Inject
    BoardRepository boards;

    @Inject
    BoardTakeover takeover;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void accessNamesTheDefaultBoard() {
        given().get("/api/access").then().statusCode(200).body("defaultBoard", equalTo("dahoam"));
    }

    @Test
    void cardWithoutBoardLandsOnTheDefaultBoard() {
        Api.asGeorg().body(Map.of("text", "Rasen mähen")).post("/api/cards").then().statusCode(201)
                .body("board", equalTo("dahoam"));
    }

    @Test
    void boardWithoutNameIsTheDefaultBoard() {
        Api.createCard("Rasen mähen", null, "dahoam");

        Api.asGeorg().get("/api/board").then().statusCode(200).body("board", equalTo("dahoam"))
                .body("focus", equalTo(true));
    }

    @Test
    void freshStartListsOnlyTheDefaultBoard() {
        forgetBoards();

        takeover.takeOver();

        JsonPath list = boards();
        assertThat(list.getList("name")).containsExactly("dahoam");
        assertThat(list.getList("openCardCount")).containsExactly(0);
        assertThat(list.getList("deletable")).containsExactly(false);
    }

    @Test
    void formerDefaultBoardIsAnOrdinaryBoard() {
        storeFormerDefault();

        JsonPath list = boards();
        assertThat(list.getList("name")).containsExactly("cms", "dahoam");
        assertThat(list.getList("deletable")).containsExactly(true, false);

        Api.asGeorg().delete("/api/boards/dahoam").then().statusCode(409).body("fields", hasKey("board"));
        Api.asGeorg().delete("/api/boards/cms").then().statusCode(204);
        assertThat(boards().getList("name")).containsExactly("dahoam");
    }

    @Transactional
    void forgetBoards() {
        boards.deleteAll();
    }

    @Transactional
    void storeFormerDefault() {
        boards.ensure("cms", BoardRepository.SYSTEM);
    }

    private static JsonPath boards() {
        return Api.asGeorg().get("/api/boards").then().statusCode(200).extract().jsonPath();
    }
}
