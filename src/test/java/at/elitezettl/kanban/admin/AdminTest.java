package at.elitezettl.kanban.admin;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.notification.NotificationPendingRepository;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.FlakyMailTransport;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;

/**
 * Who is an administrator (client role admin of cms-kanban) and the test mail.
 */
@QuarkusTest
class AdminTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;

    @Inject
    TestData testData;

    @Inject
    MockMailbox mailbox;

    @Inject
    FlakyMailTransport transport;

    @Inject
    NotificationPendingRepository pending;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void holderOfTheClientRoleIsAdmin() {
        me(Tokens.georg()).body("admin", equalTo(true));
    }

    @Test
    void realmRoleOfTheSameNameDoesNotCount() {
        me(Tokens.withRealmRoles(FakeKeycloakUsers.SINA, "Sina Muster", List.of("admin", "default-roles-elite")))
                .body("admin", equalTo(false))
                .body("roles", hasItem("admin"));
    }

    @Test
    void roleOfAnotherClientDoesNotCount() {
        me(Tokens.withResourceAccess(FakeKeycloakUsers.SINA, "Sina Muster",
                Map.of("elite-wiki", Map.of("roles", List.of("admin")),
                        "cms-kanban", Map.of("roles", List.of("kanban-lane")))))
                .body("admin", equalTo(false));
    }

    @Test
    void tokenWithoutResourceAccessIsNoAdmin() {
        me(Tokens.withResourceAccess(FakeKeycloakUsers.SINA, "Sina Muster", null)).body("admin", equalTo(false));
        me(Tokens.sina()).body("admin", equalTo(false));
    }

    @Test
    void mailServerAccepts() {
        testMail(Tokens.georg(), Map.of("to", GEORG)).statusCode(200)
                .body("sent", equalTo(true))
                .body("to", equalTo(GEORG));

        List<Mail> mails = mailbox.getMailsSentTo(GEORG);
        assertThat(mails).hasSize(1);
        assertThat(mails.getFirst().getSubject()).isEqualTo("TeamLanes: Testmail von kanban.elite-zettl.at");
        assertThat(mails.getFirst().getText()).contains("Testmail", "Georg Huber",
                "https://kanban.elite-zettl.at");
        long recorded = QuarkusTransaction.requiringNew().call(pending::count);
        assertThat(recorded).isZero();
    }

    @Test
    void mailServerRefuses() {
        transport.setFailing(true);

        testMail(Tokens.georg(), Map.of("to", GEORG)).statusCode(502)
                .body("message", containsString("Connection refused: smtp.test.invalid"));

        assertThat(mailbox.getTotalMessagesSent()).isZero();
    }

    @Test
    void notAnAdministrator() {
        testMail(Tokens.sina(), Map.of("to", GEORG)).statusCode(403)
                .body("message", equalTo("Only administrators may do this."));

        assertThat(mailbox.getTotalMessagesSent()).isZero();
    }

    @Test
    void notAnAdministratorWithAnInvalidAddressIsStill403() {
        testMail(Tokens.sina(), Map.of("to", "nobody")).statusCode(403);
    }

    @Test
    void invalidAddress() {
        for (String to : List.of("nobody", "", "  ", "a@b", "Georg <georg@cms-building.at>",
                "a@cms-building.at, b@cms-building.at", "a b@cms-building.at")) {
            testMail(Tokens.georg(), Map.of("to", to)).statusCode(400)
                    .body("fields.to", notNullValue());
        }
        testMail(Tokens.georg(), Map.of()).statusCode(400).body("fields.to", notNullValue());
        assertThat(mailbox.getTotalMessagesSent()).isZero();
    }

    @Test
    void withoutTokenIsUnauthorized() {
        given().contentType(ContentType.JSON).body(Map.of("to", GEORG)).post("/api/admin/test-mail").then()
                .statusCode(401);
    }

    private static ValidatableResponse me(String token) {
        return given().auth().oauth2(token).get("/api/me").then().statusCode(200);
    }

    private static ValidatableResponse testMail(String token, Map<String, String> body) {
        return given().auth().oauth2(token).contentType(ContentType.JSON).body(body).post("/api/admin/test-mail")
                .then();
    }
}
