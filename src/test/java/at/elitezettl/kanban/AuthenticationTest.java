package at.elitezettl.kanban;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * Every {@code /api} endpoint needs a valid token; health and OpenAPI do not.
 */
@QuarkusTest
class AuthenticationTest {

    @Inject
    TestData testData;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of("GET", "/api/board"),
                Arguments.of("GET", "/api/board/events"),
                Arguments.of("GET", "/api/lanes"),
                Arguments.of("POST", "/api/lanes/sync"),
                Arguments.of("GET", "/api/cards"),
                Arguments.of("GET", "/api/cards/1"),
                Arguments.of("POST", "/api/cards"),
                Arguments.of("PATCH", "/api/cards/1"),
                Arguments.of("DELETE", "/api/cards/1"),
                Arguments.of("POST", "/api/cards/1/move"),
                Arguments.of("POST", "/api/cards/1/done"),
                Arguments.of("POST", "/api/cards/1/reopen"),
                Arguments.of("GET", "/api/me"),
                Arguments.of("GET", "/api/unknown"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void withoutTokenIsUnauthorized(String method, String path) {
        given().contentType(ContentType.JSON).body("{}").request(method, path).then().statusCode(401);
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void withExpiredTokenIsUnauthorized(String method, String path) {
        given().auth().oauth2(Tokens.expired()).contentType(ContentType.JSON).body("{}").request(method, path)
                .then().statusCode(401);
    }

    @Test
    void expiredTokenCreatesNoCard() {
        given().auth().oauth2(Tokens.expired()).contentType(ContentType.JSON).body(Map.of("text", "Karte"))
                .post("/api/cards").then().statusCode(401);

        assertThat(Api.asGeorg().get("/api/cards").jsonPath().getList("$")).isEmpty();
    }

    @Test
    void tokenForAnotherAudienceIsUnauthorized() {
        given().auth().oauth2(Tokens.forAudience("elite-wiki")).get("/api/board").then().statusCode(401);
    }

    @Test
    void tokenFromAnotherIssuerIsUnauthorized() {
        given().auth().oauth2(Tokens.fromIssuer("https://evil.invalid/realms/elite")).get("/api/board").then()
                .statusCode(401);
    }

    @Test
    void malformedTokenIsUnauthorized() {
        given().auth().oauth2("not-a-token").get("/api/board").then().statusCode(401);
    }

    @Test
    void validTokenIsAccepted() {
        given().auth().oauth2(Tokens.georg()).get("/api/board").then().statusCode(200);
    }

    @Test
    void everySignedInUserMayWorkOnOtherPeoplesCards() {
        long card = given().auth().oauth2(Tokens.georg()).contentType(ContentType.JSON)
                .body(Map.of("text", "Für Sina", "assignee", FakeKeycloakUsers.SINA)).post("/api/cards")
                .then().statusCode(201).body("createdBy", equalTo(FakeKeycloakUsers.GEORG))
                .extract().jsonPath().getLong("id");

        given().auth().oauth2(Tokens.of(FakeKeycloakUsers.ANNA, "Anna Berger", Duration.ofMinutes(5)))
                .post("/api/cards/" + card + "/done").then().statusCode(200);
    }

    @Test
    void healthAndOpenApiNeedNoToken() {
        given().get("/q/health/live").then().statusCode(200).body("status", equalTo("UP"));
        given().get("/q/health/ready").then().statusCode(200).body("status", equalTo("UP"));
        given().get("/q/openapi").then().statusCode(200);
    }
}
