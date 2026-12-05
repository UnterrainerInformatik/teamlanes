package at.elitezettl.kanban.support;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.smallrye.jwt.build.Jwt;
import io.smallrye.jwt.build.JwtClaimsBuilder;

/**
 * Access tokens signed with the test key, shaped like tokens of realm elite for client cms-kanban. Georg is an
 * administrator (client role admin of cms-kanban), Sina is not.
 */
public final class Tokens {

    public static final String ISSUER = "https://test.invalid/realms/elite";
    public static final String AUDIENCE = "cms-kanban";

    private Tokens() {
    }

    public static String georg() {
        return claims(FakeKeycloakUsers.GEORG, "Georg Huber")
                .claim("resource_access", Map.of(AUDIENCE, Map.of("roles", List.of("admin"))))
                .expiresIn(Duration.ofMinutes(5)).sign();
    }

    /** A token of {@code username} whose {@code resource_access} is {@code resourceAccess} ({@code null}: none). */
    public static String withResourceAccess(String username, String name, Map<String, Object> resourceAccess) {
        JwtClaimsBuilder claims = claims(username, name);
        if (resourceAccess != null) {
            claims.claim("resource_access", resourceAccess);
        }
        return claims.expiresIn(Duration.ofMinutes(5)).sign();
    }

    /** A token of {@code username} with the client roles {@code roles} of cms-kanban. */
    public static String withBoardRoles(String username, String name, String... roles) {
        return withResourceAccess(username, name, Map.of(AUDIENCE, Map.of("roles", List.of(roles))));
    }

    /** A token of {@code username} with the realm roles {@code realmRoles} and no client roles. */
    public static String withRealmRoles(String username, String name, List<String> realmRoles) {
        return claims(username, name).claim("realm_access", Map.of("roles", realmRoles))
                .expiresIn(Duration.ofMinutes(5)).sign();
    }

    public static String sina() {
        return of(FakeKeycloakUsers.SINA, "Sina Muster", Duration.ofMinutes(5));
    }

    public static String of(String username, String name, Duration lifetime) {
        return claims(username, name).expiresIn(lifetime).sign();
    }

    public static String expired() {
        Instant now = Instant.now();
        return claims(FakeKeycloakUsers.GEORG, "Georg Huber")
                .issuedAt(now.minus(Duration.ofHours(2)))
                .expiresAt(now.minus(Duration.ofHours(1)))
                .sign();
    }

    public static String forAudience(String audience) {
        return claims(FakeKeycloakUsers.GEORG, "Georg Huber").audience(audience).sign();
    }

    public static String fromIssuer(String issuer) {
        return claims(FakeKeycloakUsers.GEORG, "Georg Huber").issuer(issuer).sign();
    }

    private static JwtClaimsBuilder claims(String username, String name) {
        return Jwt.issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("sub-" + username)
                .claim("preferred_username", username)
                .claim("name", name)
                .claim("email", username)
                .claim("realm_access", Map.of("roles", List.of("default-roles-elite", "offline_access")));
    }
}
