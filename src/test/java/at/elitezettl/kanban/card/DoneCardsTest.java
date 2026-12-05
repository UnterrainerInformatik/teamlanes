package at.elitezettl.kanban.card;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

/**
 * {@code GET /api/cards/done}: filters, full text, the date range in the board's time zone, paging and
 * {@code lastAssignee}.
 */
@QuarkusTest
class DoneCardsTest {

    private static final String SINA = FakeKeycloakUsers.SINA;
    private static final String GEORG = FakeKeycloakUsers.GEORG;

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void newestFinishedFirst() {
        long older = Api.createCard("Älter", null);
        long newer = Api.createCard("Neuer", null);
        finishAt(older, "2026-12-01T10:00:00Z");
        finishAt(newer, "2026-12-03T10:00:00Z");
        Api.createCard("Noch offen", null);

        JsonPath done = done(Map.of("board", "cms"));

        assertThat(done.getList("cards.id", Long.class)).containsExactly(newer, older);
        assertThat(done.getInt("total")).isEqualTo(2);
        assertThat(done.getList("cards.done", Boolean.class)).containsOnly(true);
    }

    @Test
    void sameMomentGoesByHigherIdFirst() {
        long first = Api.createCard("Erste", null);
        long second = Api.createCard("Zweite", null);
        clock.set(Instant.parse("2026-12-01T10:00:00Z"));
        finish(first);
        finish(second);

        assertThat(done(Map.of()).getList("cards.id", Long.class)).startsWith(second);
    }

    @Test
    void fullTextNeedsEveryWordCaseInsensitive() {
        long kassa = Api.createCard("Lidl Kassa tauschen", null);
        long invoice = Api.createCard("Lidl Rechnung", null);
        long compound = Api.createCard("Kassatausch bei LIDL\nFiliale Wels", null);
        finish(kassa);
        finish(invoice);
        finish(compound);

        assertThat(done(Map.of("q", "lidl kassa")).getList("cards.id", Long.class))
                .containsExactlyInAnyOrder(kassa, compound);
        assertThat(done(Map.of("q", "wels")).getList("cards.id", Long.class)).containsExactly(compound);
        assertThat(done(Map.of("q", "   ")).getInt("total")).isEqualTo(3);
    }

    @Test
    void wildcardsAreLiteral() {
        long percent = Api.createCard("Rabatt 50% Lidl", null);
        long other = Api.createCard("Rabatt 500 Lidl", null);
        long underscore = Api.createCard("datei_neu", null);
        finish(percent);
        finish(other);
        finish(underscore);

        assertThat(done(Map.of("q", "50%")).getList("cards.id", Long.class)).containsExactly(percent);
        assertThat(done(Map.of("q", "i_n")).getList("cards.id", Long.class)).containsExactly(underscore);
        assertThat(done(Map.of("q", "!")).getInt("total")).isZero();
    }

    @Test
    void dateRangeUsesTheDaysOfTheBoardsTimeZone() {
        long card = Api.createCard("Nach Mitternacht in Wien", null);
        finishAt(card, "2026-11-30T23:30:00Z");

        assertThat(done(Map.of("from", "2026-12-01", "to", "2026-12-01")).getList("cards.id", Long.class))
                .containsExactly(card);
        assertThat(done(Map.of("to", "2026-11-30")).getInt("total")).isZero();
        assertThat(done(Map.of("from", "2026-12-02")).getInt("total")).isZero();
        assertThat(done(Map.of("from", "2026-11-30")).getInt("total")).isEqualTo(1);
    }

    @Test
    void lastAssigneeIsWhoHadTheCard() {
        long card = Api.createCard("Anruf Lidl", SINA);
        long open = Api.createCard("Offen erledigt", null);
        JsonPath finished = Api.asGeorg().post("/api/cards/" + card + "/done").then().statusCode(200)
                .extract().jsonPath();
        finish(open);

        assertThat(finished.getString("doneBy")).isEqualTo(GEORG);
        assertThat(finished.getString("lastAssignee")).isEqualTo(SINA);
        assertThat(finished.getString("lastAssigneeName")).isEqualTo("Sina Muster");
        JsonPath read = Api.asGeorg().get("/api/cards/" + card).jsonPath();
        assertThat(read.getString("lastAssignee")).isEqualTo(SINA);
        assertThat(done(Map.of("assignee", SINA)).getList("cards.id", Long.class)).containsExactly(card);
        assertThat(done(Map.of("assignee", GEORG)).getInt("total")).isZero();
        assertThat(done(Map.of("assignee", "offen")).getList("cards.id", Long.class)).containsExactly(open);
        assertThat(done(Map.of("assignee", "nobody@cms-building.at")).getInt("total")).isZero();
        assertThat(done(Map.of("assignee", "offen")).getString("cards[0].lastAssignee")).isNull();
    }

    @Test
    void openCardHasNoLastAssignee() {
        long card = Api.createCard("Offen", SINA);

        JsonPath read = Api.asGeorg().get("/api/cards/" + card).jsonPath();

        assertThat(read.getMap("$")).containsEntry("lastAssignee", null).containsEntry("lastAssigneeName", null);
    }

    @Test
    void createdByAndBoardFilter() {
        long byGeorg = Api.createCard("Von Georg", null, "elektrik");
        long bySina = given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON)
                .body(Map.of("text", "Von Sina", "board", "elektrik")).post("/api/cards").then().statusCode(201)
                .extract().jsonPath().getLong("id");
        long onCms = Api.createCard("Auf cms", null);
        finish(byGeorg);
        finish(bySina);
        finish(onCms);

        assertThat(done(Map.of("createdBy", SINA)).getList("cards.id", Long.class)).containsExactly(bySina);
        assertThat(done(Map.of("board", "elektrik", "createdBy", GEORG)).getList("cards.id", Long.class))
                .containsExactly(byGeorg);
        assertThat(done(Map.of("board", "elite")).getInt("total")).isZero();
    }

    @Test
    void pagingKeepsTheTotal() {
        for (int i = 0; i < 7; i++) {
            long card = Api.createCard("Karte " + i, null);
            finishAt(card, "2026-12-0" + (i + 1) + "T10:00:00Z");
        }

        JsonPath page = done(Map.of("limit", "3", "offset", "6"));

        assertThat(page.getList("cards.title")).containsExactly("Karte 0");
        assertThat(page.getInt("total")).isEqualTo(7);
        assertThat(done(Map.of("limit", "3")).getList("cards.title")).containsExactly("Karte 6", "Karte 5", "Karte 4");
    }

    @Test
    void invalidParametersAreNamed() {
        expect400(Map.of("from", "2026-12-05", "to", "2026-12-01"), "from");
        expect400(Map.of("from", "gestern"), "from");
        expect400(Map.of("to", "2026-13-01"), "to");
        expect400(Map.of("board", "CMS"), "board");
        expect400(Map.of("board", "done"), "board");
        expect400(Map.of("limit", "0"), "limit");
        expect400(Map.of("limit", "201"), "limit");
        expect400(Map.of("limit", "viele"), "limit");
        expect400(Map.of("offset", "-1"), "offset");
    }

    @Test
    void doneIsAReservedBoardName() {
        Api.asGeorg().body(Map.of("text", "Board done", "board", "done")).post("/api/cards").then().statusCode(400)
                .body("fields", hasKey("board"));
    }

    @Test
    void reopenedCardLeavesTheListAndForgetsItsLastAssignee() {
        long card = Api.createCard("Zu früh erledigt", SINA);
        finish(card);

        JsonPath reopened = Api.asGeorg().post("/api/cards/" + card + "/reopen").then().statusCode(200)
                .extract().jsonPath();

        assertThat(reopened.getString("assignee")).isEqualTo(SINA);
        assertThat(reopened.getString("lastAssignee")).isNull();
        assertThat(Api.titlesInLane(Api.board(), SINA)).containsExactly("Zu früh erledigt");
        assertThat(done(Map.of()).getInt("total")).isZero();
    }

    private void finishAt(long id, String instant) {
        clock.set(Instant.parse(instant));
        finish(id);
    }

    private static void finish(long id) {
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
    }

    private static JsonPath done(Map<String, String> query) {
        return Api.asGeorg().queryParams(query).get("/api/cards/done").then().statusCode(200).extract().jsonPath();
    }

    private static void expect400(Map<String, String> query, String field) {
        Api.asGeorg().queryParams(query).get("/api/cards/done").then().statusCode(400).body("fields", hasKey(field));
    }
}
