package at.elitezettl.kanban.lane;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RoleResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.NotFoundException;
import jakarta.inject.Inject;

/**
 * Reads the users through the Keycloak Admin REST API with the service account of {@code cms-kanban-backend}
 * ({@code view-users} and {@code query-users}; the holders of a client role also need {@code view-clients}).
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

    @Override
    public Set<String> roleMembers(String clientId, String role) {
        RealmResource realmResource = keycloak.realm(realm);
        List<ClientRepresentation> clients = realmResource.clients().findByClientId(clientId);
        if (clients.isEmpty()) {
            return Set.of();
        }
        RoleResource roleResource = realmResource.clients().get(clients.getFirst().getId()).roles().get(role);
        Set<String> usernames = new HashSet<>();
        try {
            for (int first = 0;; first += PAGE_SIZE) {
                List<UserRepresentation> page = roleResource.getUserMembers(true, first, PAGE_SIZE);
                page.forEach(user -> usernames.add(user.getUsername()));
                if (page.size() < PAGE_SIZE) {
                    break;
                }
            }
            for (int first = 0;; first += PAGE_SIZE) {
                List<GroupRepresentation> page = new ArrayList<>(roleResource.getRoleGroupMembers(first, PAGE_SIZE));
                for (GroupRepresentation group : page) {
                    addGroupMembers(realmResource, group.getId(), usernames);
                }
                if (page.size() < PAGE_SIZE) {
                    break;
                }
            }
        } catch (NotFoundException e) {
            return Set.of();
        }
        return usernames;
    }

    /** Adds the members of a group and of all its subgroups. */
    private void addGroupMembers(RealmResource realmResource, String groupId, Set<String> usernames) {
        for (int first = 0;; first += PAGE_SIZE) {
            List<UserRepresentation> page = realmResource.groups().group(groupId).members(first, PAGE_SIZE, true);
            page.forEach(user -> usernames.add(user.getUsername()));
            if (page.size() < PAGE_SIZE) {
                break;
            }
        }
        for (int first = 0;; first += PAGE_SIZE) {
            List<GroupRepresentation> page = realmResource.groups().group(groupId).getSubGroups(first, PAGE_SIZE, true);
            for (GroupRepresentation subgroup : page) {
                addGroupMembers(realmResource, subgroup.getId(), usernames);
            }
            if (page.size() < PAGE_SIZE) {
                break;
            }
        }
    }
}
