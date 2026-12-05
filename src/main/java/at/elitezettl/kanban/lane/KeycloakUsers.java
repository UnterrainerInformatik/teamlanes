package at.elitezettl.kanban.lane;

import java.util.List;
import java.util.Set;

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

    /**
     * User names of the users who hold the client role {@code role} of the client {@code clientId}: directly, or as
     * members of a group that has the role or of one of its subgroups. Composite roles are not expanded. Empty when
     * the client or the role does not exist.
     *
     * @throws RuntimeException when Keycloak cannot be reached or refuses the request
     */
    Set<String> roleMembers(String clientId, String role);
}
