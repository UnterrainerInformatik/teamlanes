package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import java.time.Duration;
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
import jakarta.inject.Inject;

/**
 * The one deadline of a card over REST: default, set, reset, overdue, and the removed stale threshold, in calendar
 * days of Europe/Vienna.
 */
@QuarkusTest
class DeadlineTest {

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
    void newCardWithoutDueDateGetsTheDefaultDeadline() {
        JsonPath card = post(Map.of("text", "Neuer Rechner für Zeichner\nBeginnt im Oktober"));

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-27");
        assertThat(card.getInt("dueInDays")).isEqualTo(7);
        assertThat(card.getBoolean("overdue")).isFalse();
        assertThat(card.getString("priority")).isEqualTo("normal");
    }

    @Test
    void newCardWithADueDate() {
        clock.set(Instant.parse("2026-11-19T08:00:00Z"));

        JsonPath card = post(Map.of("text", "Anruf Lidl (Gudrun)", "assignee", FakeKeycloakUsers.SINA,
                "dueDate", "2026-11-20"));

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-20");
        assertThat(card.getInt("dueInDays")).isEqualTo(1);
    }

    @Test
    void dueDateInThePastIsOverdueRightAway() {
        JsonPath card = post(Map.of("text", "Verpasst", "dueDate", "2026-11-18"));

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-18");
        assertThat(card.getInt("dueInDays")).isEqualTo(-2);
        assertThat(card.getBoolean("overdue")).isTrue();
    }

    @Test
    void cardsCarryNoStaleFields() {
        JsonPath card = post(Map.of("text", "Angebot"));

        assertThat(card.getMap("$")).doesNotContainKeys("staleAfterDays", "stale");
    }

    @Test
    void staleThresholdOnCreateIsRejected() {
        Api.asGeorg().body(Map.of("text", "Angebot", "staleAfterDays", 7)).post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("staleAfterDays"));
        Api.asGeorg().body("{\"text\": \"Angebot\", \"staleAfterDays\": null}").post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("staleAfterDays"));

        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void staleThresholdOnPatchChangesNothing() {
        long id = post(Map.of("text", "Angebot")).getLong("id");

        Api.asGeorg().body(Map.of("text", "Neu", "staleAfterDays", 21)).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("staleAfterDays"));
        Api.asGeorg().body("{\"staleAfterDays\": null}").patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("staleAfterDays"));

        JsonPath card = card(id);
        assertThat(card.getString("text")).isEqualTo("Angebot");
        assertThat(card.getString("dueDate")).isEqualTo("2026-11-27");
    }

    @Test
    void earlierDueDateKeepsLaneAndPosition() {
        Api.createCard("Erste", FakeKeycloakUsers.SINA);
        long id = post(Map.of("text", "Zweite", "assignee", FakeKeycloakUsers.SINA, "dueDate", "2026-11-27"))
                .getLong("id");

        JsonPath card = Api.asGeorg().body(Map.of("dueDate", "2026-11-24")).patch("/api/cards/" + id).then()
                .statusCode(200).extract().jsonPath();

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-24");
        assertThat(card.getString("text")).isEqualTo("Zweite");
        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);
        assertThat(card.getInt("position")).isEqualTo(1);
    }

    @Test
    void laterDueDateClearsOverdue() {
        long id = post(Map.of("text", "Angebot")).getLong("id");
        clock.set(Instant.parse("2026-11-28T08:00:00Z"));
        assertThat(card(id).getBoolean("overdue")).isTrue();

        Api.asGeorg().body(Map.of("dueDate", "2026-12-11")).patch("/api/cards/" + id).then().statusCode(200)
                .body("dueDate", equalTo("2026-12-11")).body("overdue", equalTo(false));
    }

    @Test
    void clearingTheDueDateGivesTodayPlusSeven() {
        long id = post(Map.of("text", "Angebot")).getLong("id");
        clock.set(Instant.parse("2026-12-03T08:00:00Z"));

        Api.asGeorg().body(Map.of("dueDate", "2026-12-11")).patch("/api/cards/" + id).then().statusCode(200)
                .body("dueDate", equalTo("2026-12-11"));
        Api.asGeorg().body("{\"dueDate\": null}").patch("/api/cards/" + id).then().statusCode(200)
                .body("dueDate", equalTo("2026-12-10")).body("overdue", equalTo(false));
    }

    @Test
    void defaultDeadlinePassed() {
        clock.set(Instant.parse("2026-11-12T08:00:00Z"));
        long id = post(Map.of("text", "Alt")).getLong("id");

        clock.set(Instant.parse("2026-11-20T08:00:00Z"));

        JsonPath card = card(id);
        assertThat(card.getInt("ageDays")).isEqualTo(8);
        assertThat(card.getString("dueDate")).isEqualTo("2026-11-19");
        assertThat(card.getInt("dueInDays")).isEqualTo(-1);
        assertThat(card.getBoolean("overdue")).isTrue();
        assertThat(Api.board().getInt("overdueCardCount")).isEqualTo(1);
    }

    @Test
    void dueTodayIsNotOverdue() {
        long id = post(Map.of("text", "Heute", "dueDate", "2026-11-20")).getLong("id");

        assertThat(card(id).getBoolean("overdue")).isFalse();
        assertThat(Api.board().getInt("overdueCardCount")).isZero();
    }

    @Test
    void reassigningDoesNotResetTheAge() {
        long id = Api.createCard("Alt", null);
        clock.advance(Duration.ofDays(8));

        Api.move(id, FakeKeycloakUsers.GEORG, null);

        JsonPath card = card(id);
        assertThat(card.getInt("ageDays")).isEqualTo(8);
        assertThat(card.getBoolean("overdue")).isTrue();
    }

    @Test
    void doneCardsAreNeverOverdue() {
        long id = Api.createCard("Alt", null);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);

        clock.advance(Duration.ofDays(30));

        assertThat(card(id).getBoolean("overdue")).isFalse();
    }

    private static JsonPath post(Map<String, Object> fields) {
        return Api.asGeorg().body(new HashMap<>(fields)).post("/api/cards").then().statusCode(201).extract()
                .jsonPath();
    }

    private static JsonPath card(long id) {
        return Api.asGeorg().get("/api/cards/" + id).then().statusCode(200).extract().jsonPath();
    }
}
