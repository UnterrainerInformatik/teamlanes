package at.elitezettl.kanban.lane;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.UserRepresentation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Reads the users through the Keycloak Admin REST API with the service account of {@code cms-kanban-backend}.
 */
@ApplicationScoped
public class KeycloakAdminUsers implements KeycloakUsers {

    private static final int PAGE_SIZE = 100;
    private static final String SERVICE_ACCOUNT_PREFIX = "service-account-";

    @Inject
    Keycloak keycloak;

    @ConfigProperty(name = "kanban.keycloak.realm")
    String realm;

    @Override
    public List<KeycloakUser> fetchAll() {
        List<KeycloakUser> users = new ArrayList<>();
        for (int first = 0;; first += PAGE_SIZE) {
            List<UserRepresentation> page = keycloak.realm(realm).users().list(first, PAGE_SIZE);
            for (UserRepresentation user : page) {
                if (user.getServiceAccountClientId() == null && !user.getUsername().startsWith(SERVICE_ACCOUNT_PREFIX)) {
                    users.add(new KeycloakUser(user.getId(), user.getUsername(), user.getFirstName(),
                            user.getLastName(), user.getEmail(), Boolean.TRUE.equals(user.isEnabled())));
                }
            }
            if (page.size() < PAGE_SIZE) {
                return users;
            }
        }
    }
}
