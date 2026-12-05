package at.elitezettl.kanban.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.card.CardPriority;
import at.elitezettl.kanban.card.NoticeKind;
import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkiverse.mcp.server.ToolResponse;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

/**
 * Committed card changes become pending notifications for the right people only.
 */
@QuarkusTest
class NotificationRecordingTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String ANNA = FakeKeycloakUsers.ANNA;

    @Inject
    TestData testData;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    NotificationSettingRepository switches;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneSync laneSync;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void cardAssignedBySomeoneElse() {
        long id = Api.createCard("Lidl Kassa tauschen", null);

        move(asSina(), id, GEORG);

        List<NotificationPendingEntity> rows = rows();
        assertThat(rows).hasSize(1);
        NotificationPendingEntity row = rows.getFirst();
        assertThat(row.recipient).isEqualTo(GEORG);
        assertThat(row.cardId).isEqualTo(id);
        assertThat(row.kind).isEqualTo(NoticeKind.ASSIGNED);
        assertThat(row.actor).isEqualTo(FakeKeycloakUsers.SINA);
        assertThat(row.actorName).isEqualTo("Sina Muster");
        assertThat(row.board).isEqualTo("cms");
        assertThat(row.title).isEqualTo("Lidl Kassa tauschen");
        assertThat(row.createdAt).isNotNull();
    }

    @Test
    void rowCarriesTheContentBeforeAndAfter() {
        long id = Api.createCard("Lidl Kassa tauschen\n- [ ] Gerät bestellen", GEORG);
        Api.asGeorg().body(Map.of("dueDate", "2099-01-05")).patch("/api/cards/" + id).then().statusCode(200);

        asSina().body(Map.of("text", "Lidl Kassa tauschen\n- [x] Gerät bestellen", "dueDate", "2099-01-12",
                "priority", "high")).patch("/api/cards/" + id).then().statusCode(200);

        List<NotificationPendingEntity> rows = rows();
        assertThat(rows).hasSize(3).allSatisfy(row -> {
            assertThat(row.textBefore).isEqualTo("Lidl Kassa tauschen\n- [ ] Gerät bestellen");
            assertThat(row.textAfter).isEqualTo("Lidl Kassa tauschen\n- [x] Gerät bestellen");
            assertThat(row.dueBefore).isEqualTo(LocalDate.of(2099, 1, 5));
            assertThat(row.dueAfter).isEqualTo(LocalDate.of(2099, 1, 12));
            assertThat(row.priorityBefore).isEqualTo(CardPriority.NORMAL);
            assertThat(row.priorityAfter).isEqualTo(CardPriority.HIGH);
        });
    }

    @Test
    void ownChangeRecordsNothing() {
        long id = Api.createCard("Lidl Kassa tauschen", GEORG);

        Api.asGeorg().body(Map.of("dueDate", "2099-01-05")).patch("/api/cards/" + id).then().statusCode(200);

        assertThat(rows()).isEmpty();
    }

    @Test
    void cardTakenAwayNotifiesBoth() {
        long id = Api.createCard("Lidl Kassa tauschen", GEORG);

        move(asSina(), id, ANNA);

        assertThat(rows()).extracting(row -> row.recipient, row -> row.kind, row -> row.targetName)
                .containsExactlyInAnyOrder(
                        tuple(GEORG, NoticeKind.UNASSIGNED, "Anna Berger"),
                        tuple(ANNA, NoticeKind.ASSIGNED, null));
    }

    @Test
    void disabledPersonIsNotNotified() {
        long id = Api.createCard("Lidl Kassa tauschen", ANNA);
        keycloak.put(new KeycloakUser("kc-anna", ANNA, "Anna", "Berger", ANNA, false));
        laneSync.sync();
        QuarkusTransaction.requiringNew().run(() -> pending.deleteAll());

        asSina().body(Map.of("text", "Lidl Kassa tauschen\nFiliale Wels")).patch("/api/cards/" + id).then()
                .statusCode(200);

        assertThat(rows()).isEmpty();
    }

    @Test
    void personWithoutEmailIsNotNotified() {
        keycloak.put(new KeycloakUser("kc-anna", ANNA, "Anna", "Berger", null, true));
        laneSync.sync();

        Api.createCard("Lidl Kassa tauschen", ANNA);

        assertThat(rows()).isEmpty();
    }

    @Test
    void switchedOffPersonIsNotNotified() {
        switchOff(ANNA);

        Api.createCard("Lidl Kassa tauschen", ANNA);

        assertThat(rows()).isEmpty();
    }

    @Test
    void mcpToolCallBySomeoneElse() {
        long id = Api.createCard("Lidl Kassa tauschen", GEORG);
        McpAssured.McpStreamableTestClient client = McpAssured.newStreamableClient()
                .setBearerToken(Tokens.sina()).build().connect();
        try {
            ToolResponse[] result = new ToolResponse[1];
            client.when().toolsCall("update_card", Map.of("id", id, "dueDate", "2099-01-05"),
                    response -> result[0] = response).thenAssertResults();
            assertThat(result[0].isError()).isFalse();
        } finally {
            client.disconnect();
        }

        assertThat(rows()).extracting(row -> row.recipient, row -> row.kind, row -> row.actor)
                .containsExactly(tuple(GEORG, NoticeKind.DUE,
                        FakeKeycloakUsers.SINA));
    }

    @Test
    void protectedBoardIsMailedOnlyToHolders() {
        keycloak.setRoleMembers("accounting", GEORG, ANNA, FakeKeycloakUsers.SINA);
        RequestSpecification holder = given().auth()
                .oauth2(Tokens.withBoardRoles(GEORG, "Georg Huber", "accounting")).contentType(ContentType.JSON);
        holder.body(Map.of("role", "accounting")).put("/api/boards/accounting/access").then().statusCode(200);
        long id = holder.body(Map.of("text", "Belege", "assignee", FakeKeycloakUsers.SINA, "board", "accounting"))
                .post("/api/cards").then().statusCode(201).extract().jsonPath().getLong("id");
        keycloak.setRoleMembers("accounting", GEORG, ANNA);
        laneSync.sync();
        QuarkusTransaction.requiringNew().run(pending::deleteAll);

        move(given().auth().oauth2(Tokens.withBoardRoles(GEORG, "Georg Huber", "accounting"))
                .contentType(ContentType.JSON), id, ANNA);

        assertThat(rows()).extracting(row -> row.recipient, row -> row.kind)
                .containsExactly(tuple(ANNA, NoticeKind.ASSIGNED));
    }

    private static RequestSpecification asSina() {
        return given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON);
    }

    private static void move(RequestSpecification as, long id, String assignee) {
        as.body(Collections.singletonMap("assignee", assignee)).post("/api/cards/" + id + "/move").then()
                .statusCode(200);
    }

    private List<NotificationPendingEntity> rows() {
        return QuarkusTransaction.requiringNew().call(pending::allInOrder);
    }

    private void switchOff(String username) {
        QuarkusTransaction.requiringNew().run(() -> {
            NotificationSettingEntity setting = new NotificationSettingEntity();
            setting.username = username;
            setting.enabled = false;
            setting.updatedAt = Instant.now();
            switches.persist(setting);
        });
    }
}
