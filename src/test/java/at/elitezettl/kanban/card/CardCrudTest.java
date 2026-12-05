package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
class CardCrudTest {

    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");

    @Inject
    TestData testData;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void newCardWithoutAssigneeGoesToTheEndOfOffen() {
        Api.createCard("Erste Karte", null);
        String inSevenDays = LocalDate.now(VIENNA).plusDays(7).toString();

        Response response = Api.asGeorg().body(Map.of("text", "Neuer Rechner für Zeichner\nBeginnt im Oktober"))
                .post("/api/cards");

        response.then().statusCode(201)
                .header("Location", endsWith("/api/cards/" + response.jsonPath().getLong("id")))
                .body("assignee", nullValue())
                .body("position", equalTo(1))
                .body("title", equalTo("Neuer Rechner für Zeichner"))
                .body("done", equalTo(false))
                .body("overdue", equalTo(false))
                .body("ageDays", equalTo(0))
                .body("priority", equalTo("normal"))
                .body("dueDate", equalTo(inSevenDays))
                .body("dueInDays", equalTo(7));
        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Erste Karte", "Neuer Rechner für Zeichner");
    }

    @Test
    void newCardWithADueDate() {
        Map<String, Object> body = new HashMap<>();
        body.put("text", "Anruf Lidl (Gudrun)");
        body.put("assignee", FakeKeycloakUsers.SINA);
        body.put("dueDate", "2026-11-20");

        Api.asGeorg().body(body).post("/api/cards").then().statusCode(201)
                .body("dueDate", equalTo("2026-11-20"))
                .body("assignee", equalTo(FakeKeycloakUsers.SINA));
    }

    @Test
    void invalidDueDateIsRejected() {
        for (Object dueDate : List.of("20.11.2026", "2026-11-31", "morgen", 20261120)) {
            Api.asGeorg().body(Map.of("text", "Anruf", "dueDate", dueDate)).post("/api/cards").then()
                    .statusCode(400)
                    .body("fields", hasKey("dueDate"));
        }
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void dueDateInThePastIsAccepted() {
        Api.asGeorg().body(Map.of("text", "Verpasst", "dueDate", "2020-01-01")).post("/api/cards").then()
                .statusCode(201)
                .body("dueDate", equalTo("2020-01-01"));
    }

    @Test
    void daysUntilDueCannotBeSent() {
        Map<String, Object> body = new HashMap<>();
        body.put("text", "Anruf");
        body.put("dueDate", LocalDate.now(VIENNA).plusDays(1).toString());
        body.put("dueInDays", 99);

        Api.asGeorg().body(body).post("/api/cards").then().statusCode(201).body("dueInDays", equalTo(1));
    }

    @Test
    void checklistCountsCannotBeSent() {
        Api.asGeorg().body(Map.of("text", "Test", "checklistTotal", 5, "checklistDone", 5)).post("/api/cards").then()
                .statusCode(201)
                .body("checklistTotal", equalTo(0))
                .body("checklistDone", equalTo(0));
    }

    @Test
    void tickingABoxUpdatesTheCounts() {
        long id = Api.asGeorg().body(Map.of("text", "Rechner Sabrina\n- [ ] Neu aufsetzen")).post("/api/cards")
                .then().statusCode(201)
                .body("checklistTotal", equalTo(1))
                .body("checklistDone", equalTo(0))
                .extract().jsonPath().getLong("id");

        Api.asGeorg().body(Map.of("text", "Rechner Sabrina\n- [x] Neu aufsetzen")).patch("/api/cards/" + id).then()
                .statusCode(200)
                .body("checklistTotal", equalTo(1))
                .body("checklistDone", equalTo(1));
    }

    @Test
    void patchSetsAndClearsTheDueDate() {
        long id = Api.createCard("Anruf", null);
        String later = LocalDate.now(VIENNA).plusDays(21).toString();

        Api.asGeorg().body(Map.of("dueDate", later)).patch("/api/cards/" + id).then()
                .statusCode(200).body("dueDate", equalTo(later));
        Api.asGeorg().body(Map.of("text", "Anruf Lidl")).patch("/api/cards/" + id).then()
                .statusCode(200).body("dueDate", equalTo(later));
        Api.asGeorg().body("{\"dueDate\": null}").patch("/api/cards/" + id).then()
                .statusCode(200)
                .body("dueDate", equalTo(LocalDate.now(VIENNA).plusDays(7).toString()))
                .body("dueInDays", equalTo(7));
    }

    @Test
    void patchRejectsAnInvalidDueDate() {
        long id = Api.createCard("Anruf", null);
        Api.asGeorg().body(Map.of("dueDate", "2026-11-27")).patch("/api/cards/" + id).then().statusCode(200);

        Api.asGeorg().body(Map.of("dueDate", "27.11.")).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("dueDate"));
        Api.asGeorg().body(Map.of("dueDate", 3)).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("dueDate"));
        Api.asGeorg().get("/api/cards/" + id).then().body("dueDate", equalTo("2026-11-27"));
    }

    @Test
    void newCardForAPersonGoesToTheEndOfTheirLane() {
        Api.createCard("Angebot Drucker", FakeKeycloakUsers.SINA);

        Api.createCard("Anruf Lidl (Gudrun) bis Fr 20.11.", FakeKeycloakUsers.SINA);

        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.SINA))
                .containsExactly("Angebot Drucker", "Anruf Lidl (Gudrun) bis Fr 20.11.");
    }

    @Test
    void unknownAssigneeIsRejected() {
        Api.asGeorg().body(Map.of("text", "Anruf", "assignee", "sina")).post("/api/cards").then()
                .statusCode(400)
                .body("fields", hasKey("assignee"));
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void titleIsTheFirstNonBlankLineTrimmed() {
        long id = Api.createCard("\n  Rechner Sabrina einrichten  \nkommt von Reparatur", null);

        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getString("title"))
                .isEqualTo("Rechner Sabrina einrichten");
    }

    @Test
    void cardCarriesEveryField() {
        long id = Api.createCard("Rechner", null);

        Map<String, Object> card = Api.asGeorg().get("/api/cards/" + id).jsonPath().getMap("$");

        assertThat(card).containsKeys("id", "text", "title", "assignee", "position", "ageDays",
                "overdue", "dueDate", "dueInDays", "done", "createdAt", "createdBy", "createdByName", "updatedAt", "updatedBy", "doneAt",
                "doneBy");
        assertThat((String) card.get("createdAt")).endsWith("Z");
    }

    @Test
    void queryByAssigneeReturnsThatLaneInOrderWithoutDoneCards() {
        Api.createCard("Erste", FakeKeycloakUsers.SINA);
        long done = Api.createCard("Erledigt", FakeKeycloakUsers.SINA);
        Api.createCard("Dritte", FakeKeycloakUsers.SINA);
        Api.createCard("Offene", null);
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);

        List<String> sina = Api.asGeorg().queryParam("assignee", FakeKeycloakUsers.SINA).get("/api/cards")
                .then().statusCode(200).extract().jsonPath().getList("title");
        List<String> offen = Api.asGeorg().queryParam("assignee", "offen").get("/api/cards").jsonPath()
                .getList("title");
        List<String> all = Api.asGeorg().get("/api/cards").jsonPath().getList("title");

        assertThat(sina).containsExactly("Erste", "Dritte");
        assertThat(offen).containsExactly("Offene");
        assertThat(all).containsExactly("Offene", "Erste", "Dritte");
    }

    @Test
    void patchChangesOnlyTheGivenFields() {
        Api.createCard("Erste", FakeKeycloakUsers.SINA);
        long id = Api.createCard("Zweite\nDetails", FakeKeycloakUsers.SINA);

        JsonPath card = Api.asGeorg().body(Map.of("text", "Zweite, geändert")).patch("/api/cards/" + id)
                .then().statusCode(200).extract().jsonPath();

        assertThat(card.getString("title")).isEqualTo("Zweite, geändert");
        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);
        assertThat(card.getInt("position")).isEqualTo(1);
        assertThat(card.getString("dueDate")).isEqualTo(LocalDate.now(VIENNA).plusDays(7).toString());
    }

    @Test
    void patchValidatesLikeCreate() {
        long id = Api.createCard("Erste", null);

        Api.asGeorg().body(Map.of("text", " ")).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("text"));
        Api.asGeorg().body(Map.of("priority", "urgent")).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("priority"));
        Api.asGeorg().body(Map.of("priority", 1)).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("priority"));
        Api.asGeorg().body("{\"text\": null}").patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("text"));
        Api.asGeorg().body(Map.of("text", "x")).patch("/api/cards/999999").then().statusCode(404);
    }

    @Test
    void longTextIsKeptInFull() {
        String text = "Server-Umzug Halle 2\n" + "Details ".repeat(8750);
        String expected = text.strip();

        long id = Api.createCard(text, null);

        JsonPath card = Api.asGeorg().get("/api/cards/" + id).jsonPath();
        assertThat(card.getString("title")).isEqualTo("Server-Umzug Halle 2");
        assertThat(card.getString("text")).isEqualTo(expected);
    }

    @Test
    void textLimitsAreEnforcedOnCreate() {
        Api.asGeorg().body(Map.of("text", textOfLength(CardEntity.MAX_TEXT_LENGTH))).post("/api/cards").then()
                .statusCode(201);
        Api.asGeorg().body(Map.of("text", textOfLength(CardEntity.MAX_TEXT_LENGTH + 1))).post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("text"));
        Api.asGeorg().body(Map.of("text", "x".repeat(CardEntity.MAX_TITLE_LENGTH + 1) + "\nDetails"))
                .post("/api/cards").then()
                .statusCode(400).body("fields", hasKey("text"));
    }

    @Test
    void textLimitsAreEnforcedOnPatch() {
        long id = Api.createCard("Erste", null);

        Api.asGeorg().body(Map.of("text", textOfLength(CardEntity.MAX_TEXT_LENGTH))).patch("/api/cards/" + id).then()
                .statusCode(200);
        Api.asGeorg().body(Map.of("text", textOfLength(CardEntity.MAX_TEXT_LENGTH + 1))).patch("/api/cards/" + id)
                .then().statusCode(400).body("fields", hasKey("text"));
        Api.asGeorg().body(Map.of("text", "x".repeat(CardEntity.MAX_TITLE_LENGTH + 1) + "\nDetails"))
                .patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("text"));
    }

    @Test
    void patchIgnoresPosition() {
        Api.createCard("Erste", null);
        long id = Api.createCard("Zweite", null);

        Api.asGeorg().body(Map.of("position", 0)).patch("/api/cards/" + id)
                .then().statusCode(200).body("assignee", nullValue()).body("position", equalTo(1));
    }

    @Test
    void invalidFieldInAPatchChangesNothing() {
        long id = Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);

        Api.asGeorg().body(Map.of("text", "Neu", "assignee", "sina")).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("assignee"));
        Api.asGeorg().body(Map.of("text", "Neu", "dueDate", "morgen")).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("dueDate"));
        Api.asGeorg().body(Map.of("text", "Neu", "assignee", 7)).patch("/api/cards/" + id).then()
                .statusCode(400).body("fields", hasKey("assignee"));

        JsonPath card = Api.asGeorg().get("/api/cards/" + id).jsonPath();
        assertThat(card.getString("text")).isEqualTo("Anruf Lidl");
        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);
    }

    @Test
    void deleteRemovesTheCardAndClosesTheGap() {
        long first = Api.createCard("Erste", null);
        Api.createCard("Zweite", null);

        Api.asGeorg().delete("/api/cards/" + first).then().statusCode(204);

        Api.asGeorg().get("/api/cards/" + first).then().statusCode(404);
        Api.asGeorg().delete("/api/cards/" + first).then().statusCode(404);
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("position")).containsExactly(0);
    }

    /** A text with a short first line and exactly {@code length} characters. */
    private static String textOfLength(int length) {
        String title = "Titel\n";
        return title + "x".repeat(length - title.length());
    }
}
