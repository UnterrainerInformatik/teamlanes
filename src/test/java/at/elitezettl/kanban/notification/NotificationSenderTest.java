package at.elitezettl.kanban.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.FlakyMailTransport;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Batching with quiet period and maximum delay, retry and giving up, with a clock the tests move.
 */
@QuarkusTest
class NotificationSenderTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;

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
    FlakyMailTransport transport;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void burstOfEditsGivesOneMailAfterTheQuietPeriod() {
        long id = Api.createCard("Lidl Kassa tauschen", GEORG);
        for (int i = 1; i <= 4; i++) {
            editAsSina(id, "Lidl Kassa tauschen\nVersuch " + i);
            clock.advance(Duration.ofSeconds(30));
        }

        clock.advance(Duration.ofMinutes(4));
        assertThat(sender.run()).isZero();
        clock.advance(Duration.ofMinutes(1));
        assertThat(sender.run()).isEqualTo(1);

        List<Mail> mails = mails();
        assertThat(mails).hasSize(1);
        Mail mail = mails.getFirst();
        assertThat(mail.getSubject()).isEqualTo("TeamLanes: 1 Karte geändert");
        assertThat(mail.getText()).containsOnlyOnce("Lidl Kassa tauschen").contains("Text geändert von Sina Muster");
        assertThat(mail.getHtml()).contains("Lidl Kassa tauschen");
        assertThat(pendingCount()).isZero();
        assertThat(sender.run()).isZero();
    }

    @Test
    void steadyStreamIsSentAfterTheMaximumDelay() {
        long id = Api.createCard("Lidl Kassa tauschen", GEORG);
        int sentAt = -1;
        for (int minute = 0; minute <= 60; minute += 3) {
            editAsSina(id, "Lidl Kassa tauschen\nStand " + minute);
            if (sender.run() > 0 && sentAt < 0) {
                sentAt = minute;
            }
            clock.advance(Duration.ofMinutes(3));
        }

        assertThat(sentAt).isEqualTo(30);
        assertThat(mails()).hasSize(1);
        assertThat(sender.run()).isEqualTo(1);
        assertThat(mails()).hasSize(2);
    }

    @Test
    void failedMailIsTriedAgain() {
        long id = Api.createCard("Lidl Kassa tauschen", null);
        moveAsSina(id, GEORG);
        clock.advance(Duration.ofMinutes(6));
        transport.setFailing(true);

        assertThat(sender.run()).isZero();
        assertThat(pendingCount()).isEqualTo(1);

        transport.setFailing(false);
        clock.advance(Duration.ofMinutes(1));
        assertThat(sender.run()).isEqualTo(1);
        assertThat(mails()).hasSize(1);
        assertThat(mails().getFirst().getText()).contains("zugewiesen von Sina Muster");
    }

    @Test
    void givesUpAfterADay() {
        long id = Api.createCard("Lidl Kassa tauschen", null);
        moveAsSina(id, GEORG);
        transport.setFailing(true);
        clock.advance(Duration.ofMinutes(6));
        assertThat(sender.run()).isZero();

        clock.advance(Duration.ofHours(24));
        transport.setFailing(false);

        assertThat(sender.run()).isZero();
        assertThat(pendingCount()).isZero();
        assertThat(mails()).isEmpty();
    }

    @Test
    void personWhoNeverUsedTheWebClientGetsTheDefaultLanguage() {
        long id = Api.createCard("Lidl Kassa tauschen", null);
        moveAsSina(id, GEORG);
        clock.advance(Duration.ofMinutes(5));

        assertThat(sender.run()).isEqualTo(1);

        assertThat(mails().getFirst().getSubject()).isEqualTo("TeamLanes: 1 Karte geändert");
        assertThat(mails().getFirst().getText()).contains("zugewiesen von Sina Muster");
    }

    @Test
    void browserLanguageFromTheSwitchEndpointBeatsTheDefault() {
        given().auth().oauth2(Tokens.georg()).header("Accept-Language", "en-US,en;q=0.9,de;q=0.5")
                .get("/api/me/notifications").then().statusCode(200);
        long id = Api.createCard("Lidl Kassa tauschen", null);
        moveAsSina(id, GEORG);
        clock.advance(Duration.ofMinutes(5));

        assertThat(sender.run()).isEqualTo(1);

        assertThat(mails().getFirst().getSubject()).isEqualTo("TeamLanes: 1 card changed");
        assertThat(mails().getFirst().getText()).contains("assigned to you by Sina Muster");
    }

    @Test
    void ukrainianFromTheSwitchEndpoint() {
        given().auth().oauth2(Tokens.georg()).header("Accept-Language", "uk-UA,uk;q=0.9")
                .get("/api/me/notifications").then().statusCode(200);
        long id = Api.createCard("Lidl Kassa tauschen", null);
        moveAsSina(id, GEORG);
        clock.advance(Duration.ofMinutes(5));

        assertThat(sender.run()).isEqualTo(1);

        assertThat(mails().getFirst().getSubject()).isEqualTo("TeamLanes: 1 картку змінено");
        assertThat(mails().getFirst().getText()).contains("Lidl Kassa tauschen", "призначено вам користувачем Sina Muster");
    }

    private List<Mail> mails() {
        List<Mail> mails = mailbox.getMailsSentTo(GEORG);
        return mails == null ? List.of() : mails;
    }

    private long pendingCount() {
        return QuarkusTransaction.requiringNew().call(pending::count);
    }

    private static void editAsSina(long id, String text) {
        given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON).body(Map.of("text", text))
                .patch("/api/cards/" + id).then().statusCode(200);
    }

    private static void moveAsSina(long id, String assignee) {
        given().auth().oauth2(Tokens.sina()).contentType(ContentType.JSON).body(Map.of("assignee", assignee))
                .post("/api/cards/" + id + "/move").then().statusCode(200);
    }
}
