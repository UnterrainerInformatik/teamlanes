package at.elitezettl.kanban;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * Open mode ({@code KANBAN_AUTH_MODE=open}): no token, the caller is the person named by {@code X-Kanban-Person} or
 * anonymous, people are kept in the app, Keycloak is never contacted.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class OpenModeTest {

    private static final String PERSON = "X-Kanban-Person";

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneRepository lanes;

    @Inject
    BoardChangedRecorder recorder;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
        recorder.clear();
    }

    // --- the mode ---

    @Test
    void boardWithoutTokenIsServed() {
        given().get("/api/board").then().statusCode(200);
    }

    @Test
    void accessNamesOpenModeWithoutOidc() {
        given().get("/api/access").then().statusCode(200)
                .body("mode", equalTo("open"))
                .body("oidcUrl", nullValue())
                .body("clientId", nullValue())
                .body("defaultLanguage", equalTo("fr"))
                .body("defaultBoard", equalTo("cms"));
    }

    @Test
    void cardWithoutTokenIsCreated() {
        anonymous().body(Map.of("text", "Drucker")).post("/api/cards").then().statusCode(201);
    }

    @Test
    void keycloakIsNeverContacted() {
        anonymous().post("/api/lanes/sync").then().statusCode(409);

        assertThat(keycloak.fetchCount()).isZero();
    }

    @Test
    void syncAnswersConflictAndKeepsTheLanes() {
        List<String> before = anonymous().get("/api/lanes").jsonPath().getList("username");

        anonymous().post("/api/lanes/sync").then().statusCode(409)
                .body("message", containsString("/api/people"));

        assertThat(anonymous().get("/api/lanes").jsonPath().getList("username", String.class)).isEqualTo(before);
    }

    @Test
    void resourceMetadataIsGone() {
        given().get("/.well-known/oauth-protected-resource").then().statusCode(404);
        given().get("/.well-known/oauth-protected-resource/mcp").then().statusCode(404);
    }

    // --- the caller ---

    @Test
    void cardOfAChosenPersonCarriesThePerson() {
        as(TestData.ANNA).body(Map.of("text", "Drucker")).post("/api/cards").then().statusCode(201)
                .body("createdBy", equalTo(TestData.ANNA))
                .body("createdByName", equalTo("Anna Berger"))
                .body("updatedBy", equalTo(TestData.ANNA));
    }

    @Test
    void anonymousCardCarriesNoUser() {
        anonymous().body(Map.of("text", "Drucker")).post("/api/cards").then().statusCode(201)
                .body("createdBy", nullValue())
                .body("createdByName", nullValue())
                .body("updatedBy", nullValue());
    }

    @Test
    void anonymousDoneCarriesNoUser() {
        long id = createCard(as(TestData.ANNA), "Drucker");

        anonymous().post("/api/cards/" + id + "/done").then().statusCode(200)
                .body("doneBy", nullValue())
                .body("updatedBy", nullValue());
    }

    @Test
    void meOfAChosenPerson() {
        as(TestData.ANNA).get("/api/me").then().statusCode(200)
                .body("username", equalTo(TestData.ANNA))
                .body("displayName", equalTo("Anna Berger"))
                .body("roles", empty())
                .body("admin", equalTo(true));
    }

    @Test
    void meOfAnAnonymousCaller() {
        anonymous().get("/api/me").then().statusCode(200)
                .body("username", nullValue())
                .body("displayName", nullValue())
                .body("email", nullValue())
                .body("roles", empty())
                .body("admin", equalTo(true));
    }

    @Test
    void everyCallerMaySetSeasonDates() {
        anonymous().contentType(ContentType.JSON).body("[\"2026-12-24\"]").put("/api/seasons/christmas/extra-dates")
                .then().statusCode(200);
        as(TestData.ANNA).contentType(ContentType.JSON).body("[]").put("/api/seasons/christmas/extra-dates")
                .then().statusCode(200);
    }

    @Test
    void testMailIsNotAvailable() {
        anonymous().contentType(ContentType.JSON).body(Map.of("to", "georg.huber@cms-building.at"))
                .post("/api/admin/test-mail").then()
                .statusCode(409)
                .body("message", equalTo("Mail is not available in open mode."));
    }

    @Test
    void removedPersonInTheHeaderIsAnonymous() {
        anonymous().delete("/api/people/" + TestData.SINA).then().statusCode(204);

        as(TestData.SINA).get("/api/me").then().statusCode(200).body("username", nullValue());
        as(TestData.SINA).body(Map.of("text", "Drucker")).post("/api/cards").then().statusCode(201)
                .body("createdBy", nullValue());
    }

    @Test
    void unknownPersonInTheHeaderIsAnonymous() {
        as("nobody").get("/api/me").then().statusCode(200).body("username", nullValue());
    }

    @Test
    void authorizationHeaderIsIgnored() {
        given().auth().oauth2(Tokens.expired()).get("/api/board").then().statusCode(200);
        given().auth().oauth2(Tokens.georg()).get("/api/me").then().statusCode(200).body("username", nullValue());
    }

    @Test
    void ownLaneFollowsOffenForAChosenPerson() {
        createCard(anonymous(), "Drucker", TestData.GEORG);

        JsonPath board = as(TestData.ANNA).get("/api/board").then().statusCode(200).extract().jsonPath();
        assertThat(board.getList("lanes.username")).startsWith(null, TestData.ANNA);

        JsonPath anonymousBoard = anonymous().get("/api/board").then().statusCode(200).extract().jsonPath();
        assertThat(anonymousBoard.getList("lanes.username", String.class)).doesNotContain(TestData.ANNA);
    }

    // --- read marks ---

    @Test
    void anonymousChangeIsUnreadForAPerson() {
        long id = createCard(as(TestData.GEORG), "Drucker");
        as(TestData.ANNA).post("/api/cards/" + id + "/read").then().statusCode(204);
        clock.advance(Duration.ofMinutes(1));

        anonymous().body(Map.of("text", "Drucker Büro 3")).patch("/api/cards/" + id).then().statusCode(200);

        as(TestData.ANNA).get("/api/cards/" + id).then().statusCode(200).body("unread", equalTo(true));
    }

    @Test
    void anonymousCallerSeesNothingUnread() {
        long id = createCard(as(TestData.GEORG), "Drucker");

        anonymous().get("/api/cards/" + id).then().statusCode(200).body("unread", equalTo(false));
        assertThat(anonymous().get("/api/board").jsonPath().getList("lanes.cards.flatten().unread", Boolean.class))
                .isNotEmpty().containsOnly(false);
        assertThat(anonymous().get("/api/board").jsonPath().getLong("unreadCardCount")).isZero();
    }

    @Test
    void ownChangeOfAChosenPersonIsRead() {
        long id = createCard(as(TestData.ANNA), "Drucker");

        as(TestData.ANNA).body(Map.of("text", "Drucker Büro 3")).patch("/api/cards/" + id).then().statusCode(200)
                .body("unread", equalTo(false));
        as(TestData.GEORG).get("/api/cards/" + id).then().body("unread", equalTo(true));
    }

    @Test
    void anonymousReadMarkRecordsNothing() {
        long id = createCard(as(TestData.GEORG), "Drucker");

        anonymous().post("/api/cards/" + id + "/read").then().statusCode(204);
        anonymous().post("/api/cards/999999/read").then().statusCode(404);
        long rows = QuarkusTransaction.requiringNew().call(() -> lanes.getEntityManager()
                .createQuery("select count(r) from CardReadEntity r", Long.class).getSingleResult());
        assertThat(rows).isZero();
    }

    // --- people ---

    @Test
    void addAPerson() {
        anonymous().body(Map.of("displayName", "Lena Gruber")).post("/api/people").then().statusCode(201)
                .header("Location", endsWith("/api/people/lena-gruber"))
                .body("username", equalTo("lena-gruber"))
                .body("displayName", equalTo("Lena Gruber"))
                .body("firstName", equalTo("Lena"))
                .body("lastName", equalTo("Gruber"))
                .body("active", equalTo(true))
                .body("colorIndex", notNullValue());

        Map<String, Object> lane = anonymous().get("/api/lanes").jsonPath()
                .getMap("find { it.username == 'lena-gruber' }");
        assertThat(lane).containsEntry("openCardCount", 0);
        assertThat(recorder.committed()).extracting(BoardChanged::reason).contains("person added");
    }

    @Test
    void addAPersonWithUmlautsAndCollision() {
        anonymous().body(Map.of("displayName", "Jürgen Weiß")).post("/api/people").then().statusCode(201)
                .body("username", equalTo("juergen-weiss"));
        anonymous().body(Map.of("displayName", "Jürgen  Weiss")).post("/api/people").then().statusCode(201)
                .body("username", equalTo("juergen-weiss-2"))
                .body("displayName", equalTo("Jürgen Weiss"));
    }

    @Test
    void nameTakenIsConflict() {
        anonymous().body(Map.of("displayName", "anna berger")).post("/api/people").then().statusCode(409);

        assertThat(anonymous().get("/api/lanes").jsonPath().getList("username")).doesNotContain("anna-berger-2");
    }

    @Test
    void emptyOrLongNameIsBadRequest() {
        anonymous().body(Map.of("displayName", "  ")).post("/api/people").then().statusCode(400)
                .body("fields.displayName", notNullValue());
        anonymous().body(Map.of()).post("/api/people").then().statusCode(400);
        anonymous().body(Map.of("displayName", "x".repeat(81))).post("/api/people").then().statusCode(400);
    }

    @Test
    void renameKeepsTheUserNameAndTheCards() {
        long id = createCard(anonymous(), "Drucker", TestData.ANNA);

        anonymous().body(Map.of("displayName", "Anna Huber")).patch("/api/people/" + TestData.ANNA).then()
                .statusCode(200)
                .body("username", equalTo(TestData.ANNA))
                .body("displayName", equalTo("Anna Huber"));

        anonymous().get("/api/cards/" + id).then().body("assignee", equalTo(TestData.ANNA));
        assertThat(recorder.committed()).extracting(BoardChanged::reason).contains("person renamed");
    }

    @Test
    void renameToATakenNameIsConflict() {
        anonymous().body(Map.of("displayName", "Sina Muster")).patch("/api/people/" + TestData.ANNA).then()
                .statusCode(409);
        anonymous().body(Map.of("displayName", "ANNA BERGER")).patch("/api/people/" + TestData.ANNA).then()
                .statusCode(200).body("displayName", equalTo("ANNA BERGER"));
    }

    @Test
    void renameOrRemoveUnknownIsNotFound() {
        anonymous().body(Map.of("displayName", "X")).patch("/api/people/nobody").then().statusCode(404);
        anonymous().delete("/api/people/nobody").then().statusCode(404);
    }

    @Test
    void removeAPersonWithOpenCards() {
        createCard(anonymous(), "Drucker", TestData.ANNA);
        createCard(anonymous(), "Monitor", TestData.ANNA);

        anonymous().delete("/api/people/" + TestData.ANNA).then().statusCode(204);

        Map<String, Object> lane = anonymous().get("/api/lanes").jsonPath()
                .getMap("find { it.username == '" + TestData.ANNA + "' }");
        assertThat(lane).containsEntry("active", false).containsEntry("openCardCount", 2);
        anonymous().body(Map.of("text", "Maus", "assignee", TestData.ANNA)).post("/api/cards").then()
                .statusCode(400);
        assertThat(recorder.committed()).extracting(BoardChanged::reason).contains("person removed");
        anonymous().delete("/api/people/" + TestData.ANNA).then().statusCode(204);
    }

    @Test
    void sameNameAgainReactivatesTheLane() {
        anonymous().delete("/api/people/" + TestData.ANNA).then().statusCode(204);

        anonymous().body(Map.of("displayName", "Anna Berger")).post("/api/people").then().statusCode(201)
                .body("username", equalTo(TestData.ANNA))
                .body("active", equalTo(true));

        assertThat(anonymous().get("/api/lanes").jsonPath().getList("username")).contains(TestData.ANNA)
                .doesNotContain("anna-berger-2");
    }

    // --- switching from Keycloak mode ---

    @Test
    void lanesFromKeycloakCanBeRenamedAndRemoved() {
        QuarkusTransaction.requiringNew().run(() -> {
            LaneEntity lane = new LaneEntity();
            lane.keycloakId = "kc-max";
            lane.username = "max.weber@cms-building.at";
            lane.firstName = "Max";
            lane.lastName = "Weber";
            lane.email = lane.username;
            lane.active = true;
            lane.colorIndex = 3;
            lane.syncedAt = clock.instant();
            lanes.persist(lane);
        });
        createCard(anonymous(), "Drucker", "max.weber@cms-building.at");

        as("max.weber@cms-building.at").get("/api/me").then().body("displayName", equalTo("Max Weber"));
        anonymous().body(Map.of("displayName", "Max Huber")).patch("/api/people/max.weber@cms-building.at").then()
                .statusCode(200).body("displayName", equalTo("Max Huber"))
                .body("username", equalTo("max.weber@cms-building.at"));
        anonymous().delete("/api/people/max.weber@cms-building.at").then().statusCode(204);

        Map<String, Object> lane = anonymous().get("/api/lanes").jsonPath()
                .getMap("find { it.username == 'max.weber@cms-building.at' }");
        assertThat(lane).containsEntry("active", false).containsEntry("openCardCount", 1);
    }

    private static RequestSpecification anonymous() {
        return given().contentType(ContentType.JSON);
    }

    private static RequestSpecification as(String person) {
        return anonymous().header(PERSON, person);
    }

    private static long createCard(RequestSpecification caller, String text) {
        return createCard(caller, text, null);
    }

    private static long createCard(RequestSpecification caller, String text, String assignee) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("assignee", assignee);
        return caller.body(body).post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
    }
}
