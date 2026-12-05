package at.elitezettl.kanban.lane;

import java.util.List;

/**
 * Source of the realm's users. Replaced by a test double in tests.
 */
public interface KeycloakUsers {

    /**
     * All users of the realm, service accounts excluded.
     *
     * @throws RuntimeException when Keycloak cannot be reached or refuses the request
     */
    List<KeycloakUser> fetchAll();
}
