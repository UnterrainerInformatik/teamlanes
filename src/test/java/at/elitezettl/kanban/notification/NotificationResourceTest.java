package at.elitezettl.kanban.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;

@QuarkusTest
class NotificationResourceTest {

    private static final String SECONDARY = "hubercms";

    @Inject
    TestData testData;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    LaneSync laneSync;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    NotificationSettingRepository switches;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void onByDefault() {
        as(Tokens.georg()).get("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(true))
                .body("enabled", equalTo(true));
    }

    @Test
    void switchingOffDropsCollectedNotificationsAndStopsRecording() {
        createAsSina("Lidl Kassa tauschen");
        assertThat(pendingCount()).isEqualTo(1);

        as(Tokens.georg()).body(Map.of("enabled", false)).put("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(true))
                .body("enabled", equalTo(false));

        assertThat(pendingCount()).isZero();
        createAsSina("Hofer Drucker");
        assertThat(pendingCount()).isZero();
        as(Tokens.georg()).get("/api/me/notifications").then().body("enabled", equalTo(false));

        as(Tokens.georg()).body(Map.of("enabled", true)).put("/api/me/notifications").then()
                .statusCode(200)
                .body("enabled", equalTo(true));
        createAsSina("Spar Waage");
        assertThat(pendingCount()).isEqualTo(1);
    }

    @Test
    void secondaryAccountSharesTheSwitchOfTheMainAccount() {
        keycloak.put(new KeycloakUser("kc-hubercms", SECONDARY, "Georg", "Huber",
                "georg@example.org", true));
        laneSync.sync();
        as(Tokens.georg()).body(Map.of("enabled", false)).put("/api/me/notifications").then().statusCode(200);

        as(Tokens.of(SECONDARY, "Georg Huber", Duration.ofMinutes(5))).get("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(true))
                .body("enabled", equalTo(false));
    }

    @Test
    void remembersTheLanguageOfTheRequest() {
        as(Tokens.georg()).header("Accept-Language", "fr-FR,fr;q=0.9").get("/api/me/notifications").then()
                .statusCode(200);
        assertThat(language()).isEqualTo("fr");

        as(Tokens.georg()).header("Accept-Language", "pt-BR").body(Map.of("enabled", true))
                .put("/api/me/notifications").then().statusCode(200);
        assertThat(language()).isEqualTo("fr");

        as(Tokens.georg()).header("Accept-Language", "it").body(Map.of("enabled", true))
                .put("/api/me/notifications").then().statusCode(200);
        assertThat(language()).isEqualTo("it");

        as(Tokens.georg()).header("Accept-Language", "uk-UA").get("/api/me/notifications").then()
                .statusCode(200);
        assertThat(language()).isEqualTo("uk");
    }

    @Test
    void invalidBody() {
        as(Tokens.georg()).body(Map.of("enabled", "no")).put("/api/me/notifications").then()
                .statusCode(400)
                .body("fields.enabled", equalTo("enabled is required: true or false."));
        as(Tokens.georg()).body("{}").put("/api/me/notifications").then().statusCode(400);
    }

    @Test
    void notAvailableWithoutEmailAddress() {
        keycloak.put(new KeycloakUser("kc-admin", "administrator", "Admin", "Istrator", null, true));
        laneSync.sync();
        String token = Tokens.of("administrator", "Admin Istrator", Duration.ofMinutes(5));

        as(token).get("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(false))
                .body("enabled", equalTo(true));
        as(token).body(Map.of("enabled", false)).put("/api/me/notifications").then().statusCode(409);
    }

    @Test
    void withoutTokenIsUnauthorized() {
        given().get("/api/me/notifications").then().statusCode(401);
    }

    private static RequestSpecification as(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static void createAsSina(String text) {
        as(Tokens.sina()).body(Map.of("text", text, "assignee", FakeKeycloakUsers.GEORG, "board", "cms"))
                .post("/api/cards").then().statusCode(201);
    }

    private long pendingCount() {
        return QuarkusTransaction.requiringNew().call(pending::count);
    }

    private String language() {
        return QuarkusTransaction.requiringNew().call(() -> switches.findById(FakeKeycloakUsers.GEORG).language);
    }
}
