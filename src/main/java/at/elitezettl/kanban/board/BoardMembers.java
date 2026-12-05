package at.elitezettl.kanban.board;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.lane.KeycloakUsers;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * The people who hold a role that protects a board, read through the Keycloak admin API (users of the client role and
 * members of the groups that have it, subgroups included) and resolved to main accounts. Kept in memory, refreshed
 * with every lane sync and when a board's role is set. Only used to check assignees and to offer people; what a caller
 * may see always comes from the caller's own token. Composite roles are not expanded. Empty in open mode.
 */
@ApplicationScoped
public class BoardMembers {

    private static final Logger LOG = Logger.getLogger(BoardMembers.class);

    private final Map<String, Set<String>> byRole = new ConcurrentHashMap<>();

    @Inject
    KeycloakUsers keycloakUsers;

    @Inject
    LaneRepository lanes;

    @Inject
    BoardAccessRepository accessRepository;

    @Inject
    Access access;

    @ConfigProperty(name = "kanban.role-client", defaultValue = "cms-kanban")
    String roleClient;

    /**
     * The main-account user names of the holders of {@code role}; read from Keycloak on first use. Empty when Keycloak
     * cannot be reached (and then not remembered, so the next call tries again).
     */
    public Set<String> of(String role) {
        Set<String> members = byRole.get(role);
        if (members != null) {
            return members;
        }
        try {
            return refresh(role);
        } catch (RuntimeException e) {
            LOG.warnf(e, "Could not read the holders of role %s: %s", role, e.getMessage());
            return Set.of();
        }
    }

    /** Whether the person with the main-account user name {@code username} holds {@code role}. */
    public boolean holds(String role, String username) {
        return of(role).contains(username);
    }

    /**
     * Reads the holders of {@code role} from Keycloak now.
     *
     * @throws RuntimeException when Keycloak cannot be reached; the remembered holders stay
     */
    public Set<String> refresh(String role) {
        if (access.isOpen()) {
            return Set.of();
        }
        Set<String> usernames = keycloakUsers.roleMembers(roleClient, role);
        Set<String> members = QuarkusTransaction.requiringNew().call(() -> {
            Set<String> result = new HashSet<>();
            for (String username : usernames) {
                result.add(lanes.findByUsername(username).map(LaneEntity::mainLane).map(lane -> lane.username)
                        .orElse(username));
            }
            return Set.copyOf(result);
        });
        byRole.put(role, members);
        return members;
    }

    /** Reads the holders of every role that protects a board, after a lane sync. A failed role keeps its holders. */
    public void refreshAll() {
        if (access.isOpen()) {
            return;
        }
        Set<String> roles = QuarkusTransaction.requiringNew().call(() -> new HashSet<>(accessRepository.roles().values()));
        byRole.keySet().retainAll(roles);
        for (String role : roles) {
            try {
                refresh(role);
            } catch (RuntimeException e) {
                LOG.warnf(e, "Could not refresh the holders of role %s: %s", role, e.getMessage());
            }
        }
    }

    /** Forgets every remembered holder (tests). */
    public void clear() {
        byRole.clear();
    }
}
