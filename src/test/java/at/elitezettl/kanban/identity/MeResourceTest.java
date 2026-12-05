package at.elitezettl.kanban.identity;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
class MeResourceTest {

    @Test
    void withoutTokenIsUnauthorized() {
        given().get("/api/me").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "georg.huber@cms-building.at", roles = { "default-roles-elite" })
    @OidcSecurity(claims = {
            @Claim(key = "preferred_username", value = "georg.huber@cms-building.at"),
            @Claim(key = "name", value = "Georg Huber"),
            @Claim(key = "email", value = "georg.huber@cms-building.at") })
    void returnsTheIdentityFromTheToken() {
        given().get("/api/me").then()
                .statusCode(200)
                .body("username", equalTo("georg.huber@cms-building.at"))
                .body("displayName", equalTo("Georg Huber"))
                .body("email", equalTo("georg.huber@cms-building.at"))
                .body("roles", contains("default-roles-elite"))
                .body("admin", equalTo(false));
    }

    @Test
    @TestSecurity(user = "admin@example.com")
    void missingClaimsAreNull() {
        given().get("/api/me").then()
                .statusCode(200)
                .body("username", equalTo("admin@example.com"))
                .body("displayName", nullValue())
                .body("email", nullValue());
    }
}
