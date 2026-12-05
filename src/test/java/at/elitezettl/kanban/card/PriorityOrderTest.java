package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import jakarta.inject.Inject;

/**
 * Lane order: the high block above the normal block, each placed by due date and then age, manual moves within the
 * block, and dense positions after every write.
 */
@QuarkusTest
class PriorityOrderTest {

    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
        clock.set(Instant.parse("2026-11-20T08:00:00Z"));
    }

    @Test
    void highCardIsCreatedFirst() {
        create("A", null, null, null);
        create("B", null, null, null);

        JsonPath card = Api.asGeorg().body(Map.of("text", "Server Halle 2 steht", "priority", "high"))
                .post("/api/cards").then().statusCode(201).extract().jsonPath();

        assertThat(card.getString("priority")).isEqualTo("high");
        assertThat(card.getInt("position")).isZero();
        assertOffen("Server Halle 2 steht", "A", "B");
    }

    @Test
    void invalidPriorityIsRejected() {
        Api.asGeorg().body(Map.of("text", "Anruf", "priority", "urgent")).post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("priority"));
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void newCardsArePlacedByDueDateWithinTheirBlock() {
        create("Freitag", null, "2026-11-27", null);
        create("Montag", null, "2026-11-23", null);
        create("Auch Freitag", null, "2026-11-27", null);
        create("Dringend Dezember", null, "2026-12-11", "high");
        create("Dringend Mittwoch", null, "2026-11-25", "high");

        assertOffen("Dringend Mittwoch", "Dringend Dezember", "Montag", "Freitag", "Auch Freitag");
    }

    @Test
    void defaultOrderByDueDateWhenMovedIn() {
        create("A", SINA, "2026-11-23", null);
        create("C", SINA, "2026-11-25", null);
        long b = create("B", null, "2026-11-24", null);

        Api.move(b, SINA, null);

        assertLane(SINA, "A", "B", "C");
    }

    @Test
    void defaultOrderByAgeOnTheSameDueDate() {
        create("A", SINA, "2026-11-27", null);
        long b = create("B", null, "2026-11-27", null);
        clock.advance(Duration.ofHours(1));
        create("C", SINA, "2026-11-27", null);
        assertLane(SINA, "A", "C");

        Api.move(b, SINA, null);

        assertLane(SINA, "A", "B", "C");
    }

    @Test
    void dueDateChangeKeepsThePlace() {
        create("A", SINA, "2026-11-23", null);
        long b = create("B", SINA, "2026-11-27", null);

        patch(b, Map.of("dueDate", "2026-11-22")).then().statusCode(200);

        assertLane(SINA, "A", "B");
    }

    @Test
    void highCardMovedInWithoutPositionGoesAboveTheNormalCards() {
        create("A", SINA, null, null);
        create("B", SINA, null, null);
        long h = create("H", null, null, "high");

        Api.move(h, SINA, null);

        assertLane(SINA, "H", "A", "B");
    }

    @Test
    void normalCardCannotPassAHighOne() {
        create("H", SINA, null, "high");
        create("A", SINA, null, null);
        long b = create("B", SINA, null, null);

        JsonPath board = Api.move(b, SINA, 0);

        assertThat(Api.titlesInLane(board, SINA)).containsExactly("H", "B", "A");
        assertDense(board, SINA);
    }

    @Test
    void highCardCannotLeaveItsBlock() {
        long h = create("H", SINA, null, "high");
        create("A", SINA, null, null);

        JsonPath board = Api.move(h, SINA, 5);

        assertThat(Api.titlesInLane(board, SINA)).containsExactly("H", "A");
    }

    @Test
    void manualReorderWithinTheBlockStays() {
        create("A", SINA, null, null);
        create("B", SINA, null, null);
        long c = create("C", SINA, null, null);

        Api.move(c, SINA, 0);

        assertLane(SINA, "C", "A", "B");
    }

    @Test
    void raiseThePriority() {
        create("A", SINA, null, null);
        long b = create("B", SINA, null, null);

        patch(b, Map.of("priority", "high")).then().statusCode(200).body("priority", equalTo("high"))
                .body("position", equalTo(0));

        assertLane(SINA, "B", "A");
    }

    @Test
    void lowerThePriorityPlacesByDueDateBelowTheHighCards() {
        create("H1", SINA, null, "high");
        long h2 = create("H2", SINA, "2026-11-21", "high");
        create("N", SINA, "2026-11-30", null);

        patch(h2, Map.of("priority", "normal")).then().statusCode(200);

        assertLane(SINA, "H1", "H2", "N");
        patch(h2, Map.of("priority", "normal", "dueDate", "2026-12-24")).then().statusCode(200);
        assertLane(SINA, "H1", "H2", "N");
    }

    @Test
    void priorityAndAssigneeInOnePatch() {
        create("A", SINA, null, null);
        long b = create("B", null, null, null);

        patch(b, Map.of("priority", "high", "assignee", SINA)).then().statusCode(200);

        assertLane(SINA, "B", "A");
        assertOffen();
    }

    @Test
    void reopenPlacesWithinTheBlock() {
        create("A", SINA, null, null);
        long h = create("H", SINA, null, "high");
        Api.asGeorg().post("/api/cards/" + h + "/done").then().statusCode(200);

        Api.asGeorg().post("/api/cards/" + h + "/reopen").then().statusCode(200);

        assertLane(SINA, "H", "A");
    }

    @Test
    void doneCardKeepsItsPriorityWithoutAPlace() {
        long h = create("H", SINA, null, null);
        Api.asGeorg().post("/api/cards/" + h + "/done").then().statusCode(200);

        patch(h, Map.of("priority", "high")).then().statusCode(200).body("priority", equalTo("high"));
    }

    private static long create(String text, String assignee, String dueDate, String priority) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("assignee", assignee);
        if (dueDate != null) {
            body.put("dueDate", dueDate);
        }
        if (priority != null) {
            body.put("priority", priority);
        }
        return Api.asGeorg().body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }

    private static Response patch(long id, Map<String, Object> body) {
        return Api.asGeorg().body(body).patch("/api/cards/" + id);
    }

    private static void assertOffen(String... titles) {
        assertLane(null, titles);
    }

    private static void assertLane(String username, String... titles) {
        JsonPath board = Api.board();
        assertThat(Api.titlesInLane(board, username)).containsExactly(titles);
        assertDense(board, username);
    }

    private static void assertDense(JsonPath board, String username) {
        String lane = username == null ? "lanes.find { it.kind == 'OPEN' }"
                : "lanes.find { it.username == '" + username + "' }";
        List<Integer> positions = board.getList(lane + ".cards.position");
        if (positions == null) {
            return;
        }
        for (int i = 0; i < positions.size(); i++) {
            assertThat(positions.get(i)).isEqualTo(i);
        }
    }
}
