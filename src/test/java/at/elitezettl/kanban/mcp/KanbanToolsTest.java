package at.elitezettl.kanban.mcp;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkiverse.mcp.server.TextContent;
import io.quarkiverse.mcp.server.ToolResponse;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * The MCP tools behave like the REST endpoints they wrap.
 */
@QuarkusTest
class KanbanToolsTest {

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    BoardChangedRecorder recorder;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneSync laneSync;

    private McpAssured.McpStreamableTestClient client;

    @BeforeEach
    void reset() {
        testData.reset();
        recorder.clear();
        client = connect(Tokens.georg());
    }

    @AfterEach
    void disconnect() {
        client.disconnect();
    }

    @Test
    void instructionsTellTheRulesForAssigning() {
        String instructions = client.initResult().instructions();

        assertThat(instructions).contains("list_lanes", "ask the user", "lane Offen", "Never guess", "dueDate",
                "priority high", "priority parked", "liegt noch rum", "- [ ]", "progress",
                "Every new card needs a board", "user's default board", "memory", "stell mein Standard-Board auf",
                "list_done_cards")
                .doesNotContain("staleAfterDays");
    }

    @Test
    void sameInstructionsForEveryAddress() {
        McpAssured.McpStreamableTestClient oldAddress = connect(Tokens.georg(), "/mcp?board=elektrik");
        try {
            String instructions = client.initResult().instructions();

            assertThat(oldAddress.initResult().instructions()).isEqualTo(instructions);
            assertThat(instructions).doesNotContain("default board of this connection", "default board is cms", "default board is elektrik");
        } finally {
            oldAddress.disconnect();
        }
    }

    @Test
    void boardMissingIsAToolErrorAndCreatesNothing() {
        ToolResponse response = call("create_card", Map.of("text", "Drucker Büro 3"));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("board:", "default board", "ask the user");
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("id")).isEmpty();
    }

    @Test
    void blankBoardIsAToolErrorAndCreatesNothing() {
        ToolResponse response = call("create_card", Map.of("text", "Drucker Büro 3", "board", " "));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("board:");
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("id")).isEmpty();
    }

    @Test
    void boardInAnOldAddressIsIgnored() {
        McpAssured.McpStreamableTestClient oldAddress = connect(Tokens.georg(), "/mcp?board=elektrik");
        try {
            ToolResponse[] result = new ToolResponse[1];
            oldAddress.when().toolsCall("create_card", Map.of("text", "Rechner einrichten", "board", "cms"),
                    response -> result[0] = response).thenAssertResults();

            assertThat(success(result[0]).getString("board")).isEqualTo("cms");
        } finally {
            oldAddress.disconnect();
        }
    }

    @Test
    void cardForAnotherBoard() {
        assertThat(success(call("create_card", Map.of("text", "Zählerkasten", "board", "elektrik")))
                .getString("board")).isEqualTo("elektrik");
        assertThat(Api.asGeorg().get("/api/boards").jsonPath().getList("name")).containsExactly("cms", "elektrik");
    }

    @Test
    void invalidBoardIsAToolErrorNamingBoard() {
        ToolResponse response = call("create_card", Map.of("text", "Karte", "board", "Elektrik"));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("board:");
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("id")).isEmpty();
    }

    @Test
    void listCardsOfOneBoard() {
        Api.createCard("Rechner", FakeKeycloakUsers.GEORG, "cms");
        Api.createCard("Zählerkasten", FakeKeycloakUsers.GEORG, "elektrik");

        assertThat(JsonPath.from(text(call("list_cards", Map.of("board", "elektrik")))).getList("title"))
                .containsExactly("Zählerkasten");
        assertThat(JsonPath.from(text(call("list_cards", Map.of()))).getList("board"))
                .containsExactly("cms", "elektrik");
    }

    @Test
    void toolsAreListedWithDescriptions() {
        client.when().toolsList(page -> {
            assertThat(page.tools()).extracting(tool -> tool.name()).containsExactlyInAnyOrder("list_lanes",
                    "list_cards", "list_done_cards", "get_card", "create_card", "update_card", "finish_card", "reopen_card",
                    "delete_card", "list_seasons", "set_season_extra_dates", "add_person", "rename_person", "remove_person",
                    "get_my_board", "place_my_card", "set_board_access");
            assertThat(page.tools()).allSatisfy(tool -> assertThat(tool.description()).isNotBlank());
            assertThat(page.tools()).filteredOn(tool -> tool.name().equals("create_card")
                    || tool.name().equals("update_card"))
                    .allSatisfy(tool -> assertThat(tool.inputSchema().toString()).contains("- [ ]", "progress"));
            assertThat(page.tools()).filteredOn(tool -> tool.name().equals("create_card"))
                    .allSatisfy(tool -> assertThat(tool.inputSchema().toString())
                            .contains("the user's default board", "Ask the user"));
        }).thenAssertResults();
    }

    @Test
    void listLanesGivesTodayInTheBoardsTimeZone() {
        // 23:30 UTC on Wednesday is already Thursday in Vienna.
        clock.set(Instant.parse("2026-11-18T23:30:00Z"));

        JsonPath result = success(call("list_lanes", Map.of()));

        assertThat(result.getString("today")).isEqualTo("2026-11-19");
        assertThat(result.getString("weekday")).isEqualTo("Thursday");
        assertThat(result.getString("timeZone")).isEqualTo("Europe/Vienna");
    }

    @Test
    void listLanesListsEveryBoardAlsoEmptyOnes() {
        Api.createCard("Rechner", FakeKeycloakUsers.GEORG, "cms");
        Api.createCard("Drucker", null, "cms");
        Api.createCard("Zählerkasten", FakeKeycloakUsers.GEORG, "elektrik");
        Api.asGeorg().put("/api/boards/lager").then().statusCode(201);

        JsonPath result = success(call("list_lanes", Map.of()));

        assertThat(result.getList("boards.name")).containsExactly("cms", "elektrik", "lager");
        assertThat(result.getList("boards.openCardCount")).containsExactly(2, 1, 0);
        assertThat(result.getList("boards.myOpenCardCount")).containsExactly(1, 1, 0);
        assertThat(result.getList("boards.deletable")).containsExactly(false, false, true);
    }

    @Test
    void listLanesHasOffenFirstAndOnlyActivePersonLanesWithTheirNames() {
        Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);
        keycloak.remove("kc-sina");
        laneSync.sync();

        JsonPath result = success(call("list_lanes", Map.of()));

        assertThat(result.getList("lanes.displayName")).containsExactly("Offen", "Anna Berger", "Georg Huber");
        assertThat(result.getString("lanes[2].username")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(result.getString("lanes[2].firstName")).isEqualTo("Georg");
        assertThat(result.getString("lanes[2].lastName")).isEqualTo("Huber");
        assertThat(result.getString("lanes[2].email")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(result.getInt("lanes[0].openCardCount")).isZero();
    }

    @Test
    void cardCreatedOverMcpLandsAfterEarlierDueCardsAndShowsUpLive() {
        clock.set(Instant.parse("2026-11-19T09:00:00Z"));
        Api.createCard("Erste Karte", FakeKeycloakUsers.SINA);
        recorder.clear();

        JsonPath card = success(createCard(Map.of("text", "Anruf Lidl (Gudrun)", "assignee",
                FakeKeycloakUsers.SINA, "dueDate", "2026-11-30")));

        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);
        assertThat(card.getInt("position")).isEqualTo(1);
        assertThat(card.getString("dueDate")).isEqualTo("2026-11-30");
        assertThat(card.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(recorder.committed()).extracting(BoardChanged::reason).containsExactly("card created");
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.SINA))
                .containsExactly("Erste Karte", "Anruf Lidl (Gudrun)");
    }

    @Test
    void cardWithoutAssigneeOrForItGoesToOffen() {
        success(createCard(Map.of("text", "Drucker spinnt")));
        success(createCard(Map.of("text", "Neuer Laptop", "assignee", "Offen")));
        success(createCard(Map.of("text", "WLAN", "assignee", "")));

        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Drucker spinnt", "Neuer Laptop", "WLAN");
    }

    @Test
    void ownChangeThroughATool() {
        long id = given().auth().oauth2(Tokens.sina()).contentType("application/json")
                .body(Map.of("text", "Anruf Lidl")).post("/api/cards").then().statusCode(201).extract().jsonPath()
                .getLong("id");
        assertThat(success(call("get_card", Map.of("id", id))).getBoolean("unread")).isTrue();
        clock.advance(Duration.ofSeconds(1));

        JsonPath card = success(call("update_card", Map.of("id", id, "priority", "high")));

        assertThat(card.getBoolean("unread")).isFalse();
        assertThat(Api.asGeorg().get("/api/cards/" + id).jsonPath().getBoolean("unread")).isFalse();
        assertThat(given().auth().oauth2(Tokens.sina()).get("/api/cards/" + id)
                .jsonPath().getBoolean("unread")).isTrue();
    }

    @Test
    void secondaryAccountCreatesAsTheMainAccount() {
        keycloak.put(new KeycloakUser("kc-hubercms", "hubercms", "Georg", "Huber",
                "georg@example.org", true));
        laneSync.sync();
        client.disconnect();
        client = connect(Tokens.of("hubercms", "Georg Huber", Duration.ofMinutes(5)));

        JsonPath card = success(createCard(Map.of("text", "Rechnung Hofer")));

        assertThat(card.getString("createdBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(card.getString("createdByName")).isEqualTo("Georg Huber");
    }

    @Test
    void reassignAndSetADeadline() {
        long id = Api.createCard("Neuer Rechner", null);

        JsonPath card = success(call("update_card", Map.of("id", id, "assignee", FakeKeycloakUsers.GEORG,
                "dueDate", "2026-11-27")));

        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(card.getString("dueDate")).isEqualTo("2026-11-27");
        assertThat(card.getString("text")).isEqualTo("Neuer Rechner");
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG)).containsExactly("Neuer Rechner");
    }

    @Test
    void reassignedCardIsPlacedByAge() {
        long older = Api.createCard("Älter", null);
        clock.advance(Duration.ofMinutes(1));
        Api.createCard("Jünger", FakeKeycloakUsers.GEORG);

        success(call("update_card", Map.of("id", older, "assignee", FakeKeycloakUsers.GEORG)));

        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.GEORG)).containsExactly("Älter", "Jünger");
    }

    @Test
    void backToOffen() {
        long id = Api.createCard("Anruf Lidl", FakeKeycloakUsers.SINA);

        JsonPath card = success(call("update_card", Map.of("id", id, "assignee", "offen")));

        assertThat(card.getString("assignee")).isNull();
        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Anruf Lidl");
    }

    @Test
    void removeTheDueDateResetsItToTheDefault() {
        clock.set(Instant.parse("2026-11-20T09:00:00Z"));
        long id = ((Number) success(createCard(Map.of("text", "Anruf", "dueDate", "2026-12-20"))).get("id"))
                .longValue();
        clock.set(Instant.parse("2026-12-03T09:00:00Z"));

        JsonPath card = success(call("update_card", Map.of("id", id, "dueDate", "")));

        assertThat(card.getString("dueDate")).isEqualTo("2026-12-10");
    }

    @Test
    void urgentCardGoesFirst() {
        Api.createCard("Drucker spinnt", null);

        JsonPath card = success(createCard(Map.of("text", "Server Halle 2 steht", "priority", "high")));

        assertThat(card.getString("priority")).isEqualTo("high");
        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Server Halle 2 steht", "Drucker spinnt");
        JsonPath lowered = success(call("update_card", Map.of("id", card.getLong("id"), "priority", "normal")));
        assertThat(lowered.getString("priority")).isEqualTo("normal");
    }

    @Test
    void cardThatLiesAroundGoesLast() {
        Api.createCard("Drucker spinnt", null);

        JsonPath card = success(createCard(Map.of("text", "Altes Notebook entsorgen", "priority", "parked")));

        assertThat(card.getString("priority")).isEqualTo("parked");
        assertThat(card.getString("dueDate")).isNull();
        assertThat(Api.titlesInLane(Api.board(), null)).containsExactly("Drucker spinnt", "Altes Notebook entsorgen");
    }

    @Test
    void overdueOnlyAfterTheDeadline() {
        clock.set(Instant.parse("2026-11-20T09:00:00Z"));

        JsonPath card = success(createCard(Map.of("text", "Anruf", "dueDate", "2026-11-23")));

        assertThat(card.getString("dueDate")).isEqualTo("2026-11-23");
        assertThat(card.getInt("dueInDays")).isEqualTo(3);
        assertThat(card.getBoolean("overdue")).isFalse();
        clock.set(Instant.parse("2026-11-23T20:00:00Z"));
        assertThat(Api.asGeorg().get("/api/cards/" + card.getLong("id")).jsonPath().getBoolean("overdue")).isFalse();
        clock.set(Instant.parse("2026-11-24T09:00:00Z"));
        assertThat(Api.asGeorg().get("/api/cards/" + card.getLong("id")).jsonPath().getBoolean("overdue")).isTrue();
    }

    @Test
    void noStaleThreshold() {
        client.when().toolsList(page -> {
            assertThat(page.tools()).filteredOn(tool -> tool.name().equals("create_card")
                    || tool.name().equals("update_card"))
                    .hasSize(2)
                    .allSatisfy(tool -> {
                        assertThat(tool.inputSchema().toString()).doesNotContain("staleAfterDays", "stale alarm")
                                .contains("one deadline", "overdue from the day after");
                    });
        }).thenAssertResults();
    }

    @Test
    void updateChangesOnlyTheGivenFields() {
        clock.set(Instant.parse("2026-11-16T09:00:00Z"));
        long id = ((Number) success(createCard(Map.of("text", "Anruf", "assignee", FakeKeycloakUsers.SINA,
                "dueDate", "2026-11-20"))).get("id")).longValue();

        JsonPath card = success(call("update_card", Map.of("id", id, "text", "Anruf Lidl\nGudrun, 0664 123")));

        assertThat(card.getString("title")).isEqualTo("Anruf Lidl");
        assertThat(card.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);
        assertThat(card.getString("dueDate")).isEqualTo("2026-11-20");
    }

    @Test
    void listGetFinishReopenAndDelete() {
        long sina = Api.createCard("Für Sina", FakeKeycloakUsers.SINA);
        Api.createCard("Offen", null);

        assertThat(success(call("list_cards", Map.of())).getList("title")).containsExactly("Offen", "Für Sina");
        assertThat(success(call("list_cards", Map.of("assignee", FakeKeycloakUsers.SINA))).getList("title"))
                .containsExactly("Für Sina");
        assertThat(success(call("list_cards", Map.of("assignee", "offen"))).getList("title"))
                .containsExactly("Offen");

        JsonPath done = success(call("finish_card", Map.of("id", sina)));
        assertThat(done.getBoolean("done")).isTrue();
        assertThat(done.getString("doneBy")).isEqualTo(FakeKeycloakUsers.GEORG);
        assertThat(success(call("get_card", Map.of("id", sina))).getBoolean("done")).isTrue();

        JsonPath reopened = success(call("reopen_card", Map.of("id", sina)));
        assertThat(reopened.getBoolean("done")).isFalse();
        assertThat(reopened.getString("assignee")).isEqualTo(FakeKeycloakUsers.SINA);

        success(call("delete_card", Map.of("id", sina)));
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.SINA)).isEmpty();
    }

    @Test
    void unknownAssigneeIsAnErrorNamingTheFieldAndCreatesNothing() {
        ToolResponse response = createCard(Map.of("text", "Anruf Lidl", "assignee", "sina"));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("assignee: ");
        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void finishingADoneCardIsAnError() {
        long id = Api.createCard("Anruf", null);
        success(call("finish_card", Map.of("id", id)));
        recorder.clear();

        ToolResponse response = call("finish_card", Map.of("id", id));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("already done");
        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void unknownCardIsAnErrorAndTheSessionGoesOn() {
        ToolResponse response = call("get_card", Map.of("id", 999999));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("999999", "does not exist");
        assertThat(success(call("list_cards", Map.of())).getList("$")).isEmpty();
    }

    @Test
    void invalidUpdateChangesNothing() {
        long id = Api.createCard("Anruf", FakeKeycloakUsers.SINA);
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("id", id);
        arguments.put("assignee", FakeKeycloakUsers.GEORG);
        arguments.put("dueDate", "Freitag");

        ToolResponse response = call("update_card", arguments);

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("dueDate: ");
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.SINA)).containsExactly("Anruf");
    }

    @Test
    void christmasLookToday() {
        clock.set(Instant.parse("2026-11-20T09:00:00Z"));
        Api.asGeorg().body("[\"2026-12-28\"]").put("/api/seasons/new-year/extra-dates").then().statusCode(200);
        recorder.clear();

        JsonPath seasons = success(call("list_seasons", Map.of()));
        assertThat(seasons.getList("seasons.id")).contains("christmas", "new-year");
        assertThat(seasons.getList("seasons.find { it.id == 'christmas' }.extraDates")).isEmpty();

        JsonPath christmas = success(call("set_season_extra_dates",
                Map.of("season", "christmas", "dates", List.of("2026-11-20"))));

        assertThat(christmas.getList("extraDates")).containsExactly("2026-11-20");
        assertThat(success(call("list_seasons", Map.of())).getString("current")).isEqualTo("christmas");
        assertThat(recorder.committed()).extracting(BoardChanged::reason).containsExactly("season dates changed");
    }

    @Test
    void seasonToolDescriptionsTellToReadFirst() {
        client.when().toolsList(page -> {
            assertThat(page.tools()).filteredOn(tool -> tool.name().equals("set_season_extra_dates")).singleElement()
                    .satisfies(tool -> assertThat(tool.description()).contains("replaces the whole list",
                            "list_seasons first"));
        }).thenAssertResults();
    }

    @Test
    void dateOfAnotherSeasonIsAnErrorNamingIt() {
        Api.asGeorg().body("[\"2027-03-01\"]").put("/api/seasons/carnival/extra-dates").then().statusCode(200);

        ToolResponse response = call("set_season_extra_dates",
                Map.of("season", "easter", "dates", List.of("2027-03-01")));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("2027-03-01", "Fasching");
        assertThat(success(call("list_seasons", Map.of())).getList("seasons.find { it.id == 'easter' }.extraDates"))
                .isEmpty();
    }

    @Test
    void seasonDatesNeedTheAdminRole() {
        Api.asGeorg().body("[\"2026-12-24\"]").put("/api/seasons/christmas/extra-dates").then().statusCode(200);
        client.disconnect();
        client = connect(Tokens.sina());

        ToolResponse response = call("set_season_extra_dates",
                Map.of("season", "christmas", "dates", List.of("2026-12-04")));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("Only administrators may change season dates", "ask an administrator");
        assertThat(success(call("list_seasons", Map.of())).getList(
                "seasons.find { it.id == 'christmas' }.extraDates")).containsExactly("2026-12-24");
    }

    @Test
    void seasonToolAndInstructionsNameTheAdminRole() {
        assertThat(client.initResult().instructions()).contains("Only administrators may change season dates");
        client.when().toolsList(page -> {
            assertThat(page.tools()).filteredOn(tool -> tool.name().equals("set_season_extra_dates")).singleElement()
                    .satisfies(tool -> assertThat(tool.description()).contains("admin role", "administrator"));
        }).thenAssertResults();
    }

    @Test
    void unknownSeasonIsAnError() {
        ToolResponse response = call("set_season_extra_dates", Map.of("season", "summer", "dates", List.of()));

        assertThat(response.isError()).isTrue();
        assertThat(text(response)).contains("summer", "does not exist");
    }

    @Test
    void personToolsRefuseInKeycloakMode() {
        for (Map.Entry<String, Map<String, Object>> tool : Map.<String, Map<String, Object>>of(
                "add_person", Map.of("displayName", "Lena Gruber"),
                "rename_person", Map.of("username", FakeKeycloakUsers.ANNA, "displayName", "Anna Huber"),
                "remove_person", Map.of("username", FakeKeycloakUsers.ANNA)).entrySet()) {
            ToolResponse response = call(tool.getKey(), tool.getValue());

            assertThat(response.isError()).as(tool.getKey()).isTrue();
            assertThat(text(response)).contains("People come from Keycloak");
        }
        assertThat(Api.asGeorg().get("/api/lanes").jsonPath().getList("displayName")).contains("Anna Berger")
                .doesNotContain("Lena Gruber");
    }

    @Test
    void whatDidSinaFinishLastWeek() {
        long inWeek = Api.createCard("Kassa Lidl", FakeKeycloakUsers.SINA);
        long before = Api.createCard("Vorwoche", FakeKeycloakUsers.SINA);
        long notHers = Api.createCard("Nicht Sina", FakeKeycloakUsers.GEORG);
        finishAt(before, "2026-11-20T10:00:00Z");
        finishAt(inWeek, "2026-11-25T10:00:00Z");
        finishAt(notHers, "2026-11-26T10:00:00Z");

        JsonPath done = success(call("list_done_cards", Map.of("assignee", FakeKeycloakUsers.SINA, "from",
                "2026-11-23", "to", "2026-11-29")));

        assertThat(done.getList("cards.id", Long.class)).containsExactly(inWeek);
        assertThat(done.getInt("total")).isEqualTo(1);
    }

    @Test
    void findAndReopenADoneCard() {
        long card = Api.createCard("Lidl Kassa tauschen", FakeKeycloakUsers.SINA);
        Api.createCard("Lidl Rechnung", null);
        Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200);

        JsonPath found = success(call("list_done_cards", Map.of("query", "lidl kassa")));
        success(call("reopen_card", Map.of("id", found.getLong("cards[0].id"))));

        assertThat(found.getList("cards.id", Long.class)).containsExactly(card);
        assertThat(Api.titlesInLane(Api.board(), FakeKeycloakUsers.SINA)).containsExactly("Lidl Kassa tauschen");
    }

    @Test
    void doneCardsDefaultToTwentyAndRejectAnInvalidDate() {
        for (int i = 0; i < 21; i++) {
            Api.asGeorg().post("/api/cards/" + Api.createCard("Karte " + i, null) + "/done").then().statusCode(200);
        }

        JsonPath done = success(call("list_done_cards", Map.of()));
        ToolResponse invalid = call("list_done_cards", Map.of("from", "letzte Woche"));

        assertThat(done.getList("cards")).hasSize(20);
        assertThat(done.getInt("total")).isEqualTo(21);
        assertThat(invalid.isError()).isTrue();
        assertThat(text(invalid)).contains("from");
    }

    @Test
    void instructionsWithoutOpenModeParagraph() {
        assertThat(client.initResult().instructions()).doesNotContain("add_person");
    }

    private void finishAt(long id, String instant) {
        clock.set(Instant.parse(instant));
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
    }

    private static McpAssured.McpStreamableTestClient connect(String token) {
        return McpAssured.newStreamableClient().setBearerToken(token).build().connect();
    }

    private static McpAssured.McpStreamableTestClient connect(String token, String mcpPath) {
        return McpAssured.newStreamableClient().setBearerToken(token).setMcpPath(mcpPath).build().connect();
    }

    private ToolResponse call(String tool, Map<String, Object> arguments) {
        ToolResponse[] result = new ToolResponse[1];
        client.when().toolsCall(tool, arguments, response -> result[0] = response).thenAssertResults();
        return result[0];
    }

    /** {@code create_card} on board {@code cms}, as an LLM passes the user's default board. */
    private ToolResponse createCard(Map<String, Object> arguments) {
        Map<String, Object> withBoard = new HashMap<>(arguments);
        withBoard.putIfAbsent("board", "cms");
        return call("create_card", withBoard);
    }

    private static JsonPath success(ToolResponse response) {
        assertThat(response.isError()).as(() -> text(response)).isFalse();
        return JsonPath.from(text(response));
    }

    private static String text(ToolResponse response) {
        List<?> content = response.content();
        assertThat(content).hasSize(1);
        return ((TextContent) content.get(0)).text();
    }
}
