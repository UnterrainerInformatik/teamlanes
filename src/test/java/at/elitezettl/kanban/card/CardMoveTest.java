package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class CardMoveTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    BoardChangedRecorder recorder;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void moveWithoutPositionPlacesTheCardByAge() {
        Api.createCard("A", GEORG);
        clock.advance(Duration.ofDays(1));
        long b = Api.createCard("B", null);
        clock.advance(Duration.ofDays(1));
        Api.createCard("C", GEORG);

        JsonPath board = Api.move(b, GEORG, null);

        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("A", "B", "C");
    }

    @Test
    void manualReorderChangesOnlyTheRelativeOrder() {
        Api.createCard("A", GEORG);
        Api.createCard("B", GEORG);
        long c = Api.createCard("C", GEORG);

        JsonPath board = Api.move(c, GEORG, 0);

        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("C", "A", "B");
        assertThat(board.getList("lanes.find { it.username == '" + GEORG + "' }.cards.position"))
                .containsExactly(0, 1, 2);
    }

    @Test
    void movingDownWithinTheLane() {
        long a = Api.createCard("A", GEORG);
        Api.createCard("B", GEORG);
        Api.createCard("C", GEORG);

        assertThat(Api.titlesInLane(Api.move(a, GEORG, 1), GEORG)).containsExactly("B", "A", "C");
        assertThat(Api.titlesInLane(Api.move(a, GEORG, 99), GEORG)).containsExactly("B", "C", "A");
    }

    @Test
    void draggedToAPerson() {
        Api.createCard("Schon da", GEORG);
        long card = Api.createCard("Neu", null);

        JsonPath board = Api.move(card, GEORG, 0);

        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("Neu", "Schon da");
        assertThat(Api.titlesInLane(board, null)).isEmpty();
    }

    @Test
    void backToOffen() {
        long card = Api.createCard("Anruf Lidl", SINA);

        JsonPath board = Api.move(card, null, null);

        assertThat(Api.titlesInLane(board, null)).containsExactly("Anruf Lidl");
        assertThat(board.getList("lanes.username")).doesNotContain(SINA);
    }

    @Test
    void positionBeyondTheEndMeansTheEnd() {
        Api.createCard("A", SINA);
        long card = Api.createCard("B", null);

        assertThat(Api.titlesInLane(Api.move(card, SINA, 42), SINA)).containsExactly("A", "B");
    }

    @Test
    void invalidMovesAreRejected() {
        long card = Api.createCard("A", null);

        Api.asGeorg().body(Map.of("assignee", "sina")).post("/api/cards/" + card + "/move").then()
                .statusCode(400).body("fields", hasKey("assignee"));
        Api.asGeorg().body(Map.of("position", 0)).post("/api/cards/" + card + "/move").then()
                .statusCode(400).body("fields", hasKey("assignee"));
        Api.asGeorg().body(Map.of("assignee", SINA, "position", -1)).post("/api/cards/" + card + "/move").then()
                .statusCode(400).body("fields", hasKey("position"));
        Api.asGeorg().body(Map.of("assignee", SINA)).post("/api/cards/999999/move").then().statusCode(404);

        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);
        Api.asGeorg().body(Map.of("assignee", SINA)).post("/api/cards/" + card + "/move").then().statusCode(409);
    }

    @Test
    void patchReassignsAndEditsInOneRequest() {
        long card = Api.createCard("Anruf Lidl (Gudrun)", SINA);
        Api.createCard("Angebot Drucker", SINA);
        clock.advance(Duration.ofDays(1));
        Api.createCard("Neuer", GEORG);
        recorder.clear();

        JsonPath patched = Api.asGeorg()
                .body(Map.of("text", "Anruf Lidl (Gudrun)\nNummer im CRM", "assignee", GEORG))
                .patch("/api/cards/" + card).then().statusCode(200).extract().jsonPath();

        assertThat(patched.getString("text")).isEqualTo("Anruf Lidl (Gudrun)\nNummer im CRM");
        assertThat(patched.getString("assignee")).isEqualTo(GEORG);
        assertThat(patched.getInt("position")).isZero();
        JsonPath board = Api.board();
        assertThat(Api.titlesInLane(board, GEORG)).containsExactly("Anruf Lidl (Gudrun)", "Neuer");
        assertThat(Api.titlesInLane(board, SINA)).containsExactly("Angebot Drucker");
        assertThat(recorder.committed()).hasSize(1);
        assertDense();
    }

    @Test
    void patchWithTheSameAssigneeKeepsLaneAndPosition() {
        Api.createCard("A", SINA);
        Api.createCard("B", SINA);
        long c = Api.createCard("C", SINA);
        Api.move(c, SINA, 0);

        Api.asGeorg().body(Map.of("assignee", SINA, "text", "C2")).patch("/api/cards/" + c).then()
                .statusCode(200).body("position", equalTo(0));

        assertThat(Api.titlesInLane(Api.board(), SINA)).containsExactly("C2", "A", "B");
    }

    @Test
    void patchWithNullAssigneeMovesToOffen() {
        long card = Api.createCard("A", SINA);

        Api.asGeorg().body("{\"assignee\": null}").patch("/api/cards/" + card).then()
                .statusCode(200).body("assignee", nullValue());

        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("A");
    }

    @Test
    void patchWithAssigneeOnADoneCardIsAConflict() {
        long card = Api.createCard("A", SINA);
        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);

        Api.asGeorg().body(Map.of("assignee", GEORG, "text", "Neu")).patch("/api/cards/" + card).then()
                .statusCode(409);

        assertThat(Api.asGeorg().get("/api/cards/" + card).jsonPath().getString("text")).isEqualTo("A");
    }

    @Test
    void positionsStayDenseAfterMixedOperations() {
        Random random = new Random(42);
        List<String> assignees = new ArrayList<>(List.of(GEORG, SINA, FakeKeycloakUsers.ANNA));
        assignees.add(null);
        List<Long> open = new ArrayList<>();
        List<Long> done = new ArrayList<>();
        for (int step = 0; step < 80; step++) {
            clock.advance(Duration.ofMinutes(random.nextInt(600)));
            int operation = open.isEmpty() ? 0 : random.nextInt(6);
            String assignee = assignees.get(random.nextInt(assignees.size()));
            switch (operation) {
                case 0, 1 -> open.add(Api.createCard("Karte " + step, assignee));
                case 2 -> Api.move(open.get(random.nextInt(open.size())), assignee,
                        random.nextBoolean() ? null : random.nextInt(5));
                case 3 -> {
                    long id = open.remove(random.nextInt(open.size()));
                    Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
                    done.add(id);
                }
                case 4 -> {
                    if (!done.isEmpty()) {
                        long id = done.remove(random.nextInt(done.size()));
                        Api.asGeorg().post("/api/cards/" + id + "/reopen").then().statusCode(200);
                        open.add(id);
                    }
                }
                default -> Api.asGeorg().delete("/api/cards/" + open.remove(random.nextInt(open.size())))
                        .then().statusCode(204);
            }
            assertDense();
        }
    }

    private static void assertDense() {
        List<Map<String, Object>> cards = Api.asGeorg().get("/api/cards").jsonPath().getList("$");
        Map<Object, List<Integer>> positionsByLane = cards.stream().collect(Collectors.groupingBy(
                card -> card.get("assignee") == null ? "offen" : card.get("assignee"), HashMap::new,
                Collectors.mapping(card -> (Integer) card.get("position"), Collectors.toList())));
        positionsByLane.forEach((lane, positions) -> assertThat(positions)
                .as("positions in lane %s", lane)
                .containsExactlyElementsOf(IntStream.range(0, positions.size()).boxed().toList()));
    }
}
