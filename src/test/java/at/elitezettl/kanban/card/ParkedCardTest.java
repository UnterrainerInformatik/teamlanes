package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;

import java.time.Instant;
import java.util.HashMap;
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
 * Parked cards: no due date, never overdue, a block at the bottom of the lane ordered by age, and a fresh deadline
 * when they are picked up again.
 */
@QuarkusTest
class ParkedCardTest {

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
    void createAParkedCard() {
        create("A", null, null, null);

        JsonPath card = Api.asGeorg().body(Map.of("text", "Altes Notebook entsorgen", "priority", "parked"))
                .post("/api/cards").then().statusCode(201).extract().jsonPath();

        assertThat(card.getString("priority")).isEqualTo("parked");
        assertThat(card.get("dueDate") == null && card.get("dueInDays") == null).isTrue();
        assertThat(card.getBoolean("overdue")).isFalse();
        assertLane(null, "A", "Altes Notebook entsorgen");
    }

    @Test
    void parkedCardWithExplicitNullsIsAccepted() {
        Map<String, Object> body = new HashMap<>();
        body.put("text", "Altes Notebook entsorgen");
        body.put("priority", "parked");
        body.put("dueDate", null);

        Api.asGeorg().body(body).post("/api/cards").then().statusCode(201);
    }

    @Test
    void parkedCardWithADueDateIsRejected() {
        Api.asGeorg().body(Map.of("text", "Altes Notebook entsorgen", "priority", "parked", "dueDate", "2026-12-01"))
                .post("/api/cards").then().statusCode(400).body("fields", hasKey("dueDate"));

        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void parkAnExistingCard() {
        clock.set(Instant.parse("2026-11-10T08:00:00Z"));
        long a = create("A", SINA, "2026-11-18", null);
        create("P", SINA, null, "parked");
        clock.set(Instant.parse("2026-11-20T08:00:00Z"));
        create("B", SINA, null, null);
        assertThat(get(a).getBoolean("overdue")).isTrue();

        Map<String, Object> body = new HashMap<>();
        body.put("priority", "parked");
        body.put("dueDate", null);
        JsonPath card = patch(a, body).then().statusCode(200).extract().jsonPath();

        assertThat(card.get("dueDate") == null).isTrue();
        assertThat(card.getBoolean("overdue")).isFalse();
        assertLane(SINA, "B", "A", "P");
    }

    @Test
    void unparkWithoutADueDate() {
        clock.set(Instant.parse("2026-09-01T08:00:00Z"));
        long p = create("P", SINA, null, "parked");
        create("Q", SINA, null, "parked");
        clock.set(Instant.parse("2026-11-20T08:00:00Z"));
        create("A", SINA, "2026-11-25", null);
        create("B", SINA, "2026-11-30", null);

        JsonPath card = patch(p, Map.of("priority", "normal")).then().statusCode(200).extract().jsonPath();

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-27");
        assertThat(card.getBoolean("overdue")).isFalse();
        assertLane(SINA, "A", "P", "B", "Q");
    }

    @Test
    void unparkWithADueDate() {
        create("H", SINA, "2026-11-30", "high");
        create("A", SINA, null, null);
        long p = create("P", SINA, null, "parked");

        JsonPath card = patch(p, Map.of("priority", "high", "dueDate", "2026-11-23")).then().statusCode(200)
                .extract().jsonPath();

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-23");
        assertLane(SINA, "P", "H", "A");
    }

    @Test
    void thresholdForAParkedCardIsRejected() {
        long p = create("P", null, null, "parked");

        patch(p, Map.of("staleAfterDays", 14)).then().statusCode(400).body("fields", hasKey("staleAfterDays"));
        patch(p, Map.of("priority", "normal", "staleAfterDays", 14)).then().statusCode(400)
                .body("fields", hasKey("staleAfterDays"));
        patch(p, Map.of("dueDate", "2026-12-01")).then().statusCode(400).body("fields", hasKey("dueDate"));

        JsonPath card = get(p);
        assertThat(card.getString("priority")).isEqualTo("parked");
        assertThat(card.get("dueDate") == null).isTrue();
    }

    @Test
    void parkedCardsAtTheBottom() {
        create("H", SINA, null, "high");
        create("A", SINA, null, null);
        long p = create("P", null, null, "parked");

        Api.move(p, SINA, null);

        assertLane(SINA, "H", "A", "P");
    }

    @Test
    void parkedCardsByAge() {
        clock.set(Instant.parse("2026-11-16T08:00:00Z"));
        create("P1", SINA, null, "parked");
        clock.set(Instant.parse("2026-11-17T08:00:00Z"));
        long p2 = create("P2", null, null, "parked");
        clock.set(Instant.parse("2026-11-18T08:00:00Z"));
        create("P3", SINA, null, "parked");
        create("A", SINA, null, null);

        Api.move(p2, SINA, null);

        assertLane(SINA, "A", "P1", "P2", "P3");
    }

    @Test
    void normalCardCannotGoBelowAParkedOne() {
        long a = create("A", SINA, null, null);
        create("P", SINA, null, "parked");

        JsonPath board = Api.move(a, SINA, 1);

        assertThat(Api.titlesInLane(board, SINA)).containsExactly("A", "P");
    }

    @Test
    void manualReorderWithinTheParkedBlock() {
        create("P1", SINA, null, "parked");
        long p2 = create("P2", SINA, null, "parked");

        Api.move(p2, SINA, 0);

        assertLane(SINA, "P2", "P1");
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

    private static JsonPath get(long id) {
        return Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).extract().jsonPath();
    }

    private static Response patch(long id, Map<String, Object> body) {
        return Api.asGeorg().body(body).patch("/api/cards/" + id);
    }

    private static void assertLane(String username, String... titles) {
        JsonPath board = Api.board();
        assertThat(Api.titlesInLane(board, username)).containsExactly(titles);
        String lane = username == null ? "lanes.find { it.kind == 'OPEN' }"
                : "lanes.find { it.username == '" + username + "' }";
        assertThat(board.<Integer>getList(lane + ".cards.position")).isSorted().doesNotHaveDuplicates()
                .startsWith(0).hasSize(titles.length);
    }
}
