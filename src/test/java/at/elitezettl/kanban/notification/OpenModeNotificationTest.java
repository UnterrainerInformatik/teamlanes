package at.elitezettl.kanban.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Open mode: people have no e-mail address, so nothing is recorded and the switch is not available.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class OpenModeNotificationTest {

    @Inject
    TestData testData;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    NotificationSender sender;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void cardAssignedBySomeoneElseRecordsNothing() {
        given().header(CurrentUser.PERSON_HEADER, TestData.SINA).contentType(ContentType.JSON)
                .body(Map.of("text", "Lidl Kassa tauschen", "assignee", TestData.GEORG, "board", "cms"))
                .post("/api/cards").then().statusCode(201);

        assertThat(QuarkusTransaction.requiringNew().call(() -> pending.count())).isZero();
        assertThat(sender.run()).isZero();
    }

    @Test
    void switchIsNotAvailable() {
        given().header(CurrentUser.PERSON_HEADER, TestData.GEORG).get("/api/me/notifications").then()
                .statusCode(200)
                .body("available", equalTo(false))
                .body("enabled", equalTo(true));
        given().header(CurrentUser.PERSON_HEADER, TestData.GEORG).contentType(ContentType.JSON)
                .body(Map.of("enabled", false)).put("/api/me/notifications").then()
                .statusCode(409)
                .body("status", equalTo(409));
    }
}
