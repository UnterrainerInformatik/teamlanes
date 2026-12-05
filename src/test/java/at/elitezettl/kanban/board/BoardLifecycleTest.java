package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.CardRepository;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Stored boards: when a board comes into existence, explicit create, deleting an empty board, and the take-over of
 * existing boards at startup.
 */
@QuarkusTest
class BoardLifecycleTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;

    @Inject
    TestData testData;

    @Inject
    BoardRepository boards;

    @Inject
    CardRepository cards;

    @Inject
    BoardTakeover takeover;

    @Inject
    BoardChangedRecorder events;

    @BeforeEach
    void reset() {
        testData.reset();
        events.clear();
    }

    @Test
    void freshDatabaseHasTheDefaultBoard() {
        JsonPath list = boards();

        assertThat(list.getList("name")).containsExactly("cms");
        assertThat(list.getList("openCardCount")).containsExactly(0);
        assertThat(list.getList("deletable")).containsExactly(false);
    }

    @Test
    void boardStaysAfterItsLastCardIsDone() {
        long id = Api.createCard("Zählerkasten", null, "elektrik");
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);

        JsonPath list = boards();

        assertThat(list.getList("name")).containsExactly("cms", "elektrik");
        assertThat(list.getList("openCardCount")).containsExactly(0, 0);
        assertThat(list.getList("deletable")).containsExactly(false, true);
    }

    @Test
    void firstCardCreatesTheBoard() {
        Api.createCard("Inventur", null, "lager");

        JsonPath list = boards();

        assertThat(list.getList("name")).containsExactly("cms", "lager");
        assertThat(list.getList("openCardCount")).containsExactly(0, 1);
        assertThat(boards.findById("lager").createdBy).isEqualTo(GEORG);
    }

    @Test
    void readingDoesNotCreate() {
        Api.board("tippfehler");
        Api.asGeorg().queryParam("board", "tippfehler").get("/api/cards").then().statusCode(200);

        assertThat(boards().getList("name")).containsExactly("cms");
    }

    @Test
    void createExplicitly() {
        Api.asGeorg().put("/api/boards/buchhaltung").then().statusCode(201).body("name", equalTo("buchhaltung"))
                .body("openCardCount", equalTo(0)).body("myOpenCardCount", equalTo(0))
                .body("deletable", equalTo(true));

        assertThat(boards().getList("name")).containsExactly("buchhaltung", "cms");
        assertThat(events.committed()).extracting(BoardChanged::reason).containsExactly("board created");
    }

    @Test
    void createExistingChangesNothing() {
        Api.createCard("Rechner", GEORG, "cms");
        events.clear();

        Api.asGeorg().put("/api/boards/cms").then().statusCode(200).body("name", equalTo("cms"))
                .body("openCardCount", equalTo(1)).body("myOpenCardCount", equalTo(1))
                .body("deletable", equalTo(false));

        assertThat(boards().getList("name")).containsExactly("cms");
        assertThat(events.committed()).isEmpty();
    }

    @Test
    void createWithInvalidName() {
        for (String name : List.of("CMS", "api", "-x")) {
            Api.asGeorg().put("/api/boards/" + name).then().statusCode(400).body("fields", hasKey("board"));
        }
    }

    @Test
    void deleteAnEmptyBoardKeepsItsDoneCards() {
        long id = Api.createCard("Inventur", null, "lager");
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        events.clear();

        Api.asGeorg().delete("/api/boards/lager").then().statusCode(204);

        assertThat(boards().getList("name")).containsExactly("cms");
        Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).body("board", equalTo("lager"))
                .body("done", equalTo(true));
        assertThat(events.committed()).extracting(BoardChanged::reason).containsExactly("board deleted");
    }

    @Test
    void deleteABoardWithOpenCards() {
        Api.createCard("Zählerkasten", null, "elektrik");

        Api.asGeorg().delete("/api/boards/elektrik").then().statusCode(409).body("fields", hasKey("board"));

        assertThat(boards().getList("name")).containsExactly("cms", "elektrik");
    }

    @Test
    void deleteTheDefaultBoard() {
        Api.asGeorg().delete("/api/boards/cms").then().statusCode(409).body("fields", hasKey("board"));

        assertThat(boards().getList("name")).containsExactly("cms");
    }

    @Test
    void deleteAnUnknownBoard() {
        Api.asGeorg().delete("/api/boards/gibtsnicht").then().statusCode(404);
    }

    @Test
    void deleteWithInvalidName() {
        Api.asGeorg().delete("/api/boards/CMS").then().statusCode(400).body("fields", hasKey("board"));
    }

    @Test
    void boardComesBackWithANewCard() {
        Api.asGeorg().put("/api/boards/lager").then().statusCode(201);
        Api.asGeorg().delete("/api/boards/lager").then().statusCode(204);

        Api.createCard("Inventur", null, "lager");

        JsonPath list = boards();
        assertThat(list.getList("name")).containsExactly("cms", "lager");
        assertThat(list.getList("openCardCount")).containsExactly(0, 1);
    }

    @Test
    void takeOverStoresTheDefaultBoardAndBoardsWithOpenCards() {
        Api.createCard("Rechner", GEORG, "cms");
        Api.createCard("Zählerkasten", null, "elektrik");
        long done = Api.createCard("Schalter", null, "elite");
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);
        forgetBoards();

        takeover.takeOver();
        takeover.takeOver();

        assertThat(boards().getList("name")).containsExactly("cms", "elektrik");
        assertThat(boards.findById("elektrik").createdBy).isEqualTo(BoardRepository.SYSTEM);
    }

    @Transactional
    void forgetBoards() {
        boards.deleteAll();
    }

    private static JsonPath boards() {
        return Api.asGeorg().get("/api/boards").then().statusCode(200).extract().jsonPath();
    }
}
