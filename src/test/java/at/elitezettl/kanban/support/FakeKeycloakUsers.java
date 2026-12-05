package at.elitezettl.kanban.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.lane.KeycloakUsers;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

/**
 * Realm users for tests instead of the Keycloak Admin REST API.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class FakeKeycloakUsers implements KeycloakUsers {

    public static final String GEORG = "georg.huber@cms-building.at";
    public static final String SINA = "sina.muster@cms-building.at";
    public static final String ANNA = "anna.berger@cms-building.at";

    private final List<KeycloakUser> users = new CopyOnWriteArrayList<>();
    private volatile boolean unreachable;
    private final AtomicInteger fetches = new AtomicInteger();

    public void reset() {
        unreachable = false;
        users.clear();
        users.add(new KeycloakUser("kc-georg", GEORG, "Georg", "Huber", GEORG, true));
        users.add(new KeycloakUser("kc-sina", SINA, "Sina", "Muster", SINA, true));
        users.add(new KeycloakUser("kc-anna", ANNA, "Anna", "Berger", ANNA, true));
    }

    public void put(KeycloakUser user) {
        users.removeIf(existing -> existing.id().equals(user.id()));
        users.add(user);
    }

    public void remove(String id) {
        users.removeIf(existing -> existing.id().equals(id));
    }

    public void setUnreachable(boolean unreachable) {
        this.unreachable = unreachable;
    }

    /** How often the realm was read since the start, to show that open mode never contacts Keycloak. */
    public int fetchCount() {
        return fetches.get();
    }

    @Override
    public List<KeycloakUser> fetchAll() {
        fetches.incrementAndGet();
        if (unreachable) {
            throw new IllegalStateException("Connection refused: auth.elite-zettl.at");
        }
        return new ArrayList<>(users);
    }
}
