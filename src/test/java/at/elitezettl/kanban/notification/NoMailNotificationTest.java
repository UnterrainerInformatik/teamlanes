package at.elitezettl.kanban.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.NoMailProfile;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Without an SMTP host the feature is dormant: cards work as before, nothing is recorded or sent.
 */
@QuarkusTest
@TestProfile(NoMailProfile.class)
class NoMailNotificationTest {

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @Inject
    NotificationSender sender;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    MockMailbox mailbox;

    @Inject
    MailSettings settings;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void cardAssignedAsUsualAndNoMail() {
        long id = Api.createCard("Lidl Kassa tauschen", null);

        given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON)
                .body(Map.of("assignee", FakeKeycloakUsers.GEORG)).post("/api/cards/" + id + "/move").then()
                .statusCode(200);
        clock.advance(Duration.ofHours(1));

        assertThat(settings.available()).isFalse();
        assertThat(QuarkusTransaction.requiringNew().call(() -> pending.count())).isZero();
        assertThat(sender.run()).isZero();
        assertThat(mailbox.getTotalMessagesSent()).isZero();
    }

    @Test
    void switchIsNotAvailable() {
        given().auth().oauth2(Tokens.georg()).get("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(false))
                .body("enabled", equalTo(true));
        given().auth().oauth2(Tokens.georg()).contentType(ContentType.JSON).body(Map.of("enabled", false))
                .put("/api/me/notifications").then()
                .statusCode(409)
                .body("status", equalTo(409));
    }

    @Test
    void testMailSaysThatTheSmtpHostIsMissing() {
        given().auth().oauth2(Tokens.georg()).contentType(ContentType.JSON)
                .body(Map.of("to", FakeKeycloakUsers.GEORG)).post("/api/admin/test-mail").then()
                .statusCode(409)
                .body("message", equalTo("Mail is not available: KANBAN_SMTP_HOST is not set."));

        assertThat(mailbox.getTotalMessagesSent()).isZero();
    }
}
