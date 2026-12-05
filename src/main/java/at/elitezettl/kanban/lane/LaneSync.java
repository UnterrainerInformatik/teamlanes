package at.elitezettl.kanban.lane;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import org.jboss.logging.Logger;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.board.BoardMembers;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.live.BoardChanged;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

/**
 * Keeps one lane per realm user: at start-up, every {@code kanban.lane-sync.interval} and on
 * {@code POST /api/lanes/sync}, refreshing the holders of the roles that protect boards ({@link BoardMembers}) after
 * each run. Accounts of one person (same name, listed mail domains) are merged into the main
 * account's lane. One run at a time; a failed run changes nothing. Keycloak mode only: in open mode the people are
 * kept by {@link PeopleService}, the schedule does nothing and {@link #sync()} answers {@code 409}.
 */
@ApplicationScoped
public class LaneSync {

    /** Number of lane colours the clients know; {@code colorIndex} runs from 0 to this minus one. */
    public static final int COLOR_COUNT = 12;

    private static final Logger LOG = Logger.getLogger(LaneSync.class);

    private final ReentrantLock lock = new ReentrantLock();

    @Inject
    KeycloakUsers keycloakUsers;

    @Inject
    LaneRepository lanes;

    @Inject
    MergeDomains mergeDomains;

    @Inject
    PersonAccounts personAccounts;

    @Inject
    LaneColors laneColors;

    @Inject
    Access access;

    @Inject
    BoardMembers boardMembers;

    @Inject
    Clock clock;

    @Inject
    Event<BoardChanged> boardChanged;

    @Inject
    Event<LaneMerged> laneMerged;

    @Scheduled(identity = "lane-sync", every = "{kanban.lane-sync.interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (access.isOpen()) {
            return;
        }
        try {
            sync();
        } catch (ApiException e) {
            // Already logged with its cause in sync().
        }
    }

    /**
     * Runs a sync now, waiting for a running one to finish first.
     *
     * @throws ApiException 503 when Keycloak cannot be reached, 409 in open mode
     */
    public void sync() {
        if (access.isOpen()) {
            throw ApiException.conflict(PeopleService.OPEN_MODE_SYNC);
        }
        lock.lock();
        try {
            List<KeycloakUser> users;
            try {
                users = keycloakUsers.fetchAll();
            } catch (RuntimeException e) {
                LOG.warnf(e, "Lane sync failed, lanes unchanged: %s", e.getMessage());
                refreshPersonAccounts();
                throw ApiException.unavailable("Keycloak cannot be reached; the lanes were not changed.");
            }
            int changes = QuarkusTransaction.requiringNew().call(() -> apply(users));
            refreshPersonAccounts();
            boardMembers.refreshAll();
            LOG.infof("Lane sync: %d users, %d lane changes", users.size(), changes);
        } finally {
            lock.unlock();
        }
    }

    private int apply(List<KeycloakUser> users) {
        Instant now = clock.instant();
        Set<Long> seen = new HashSet<>();
        int changes = 0;
        for (KeycloakUser user : users) {
            Optional<LaneEntity> existing = lanes.findByKeycloakId(user.id())
                    .or(() -> lanes.findByUsername(user.username()));
            LaneEntity lane = existing.orElseGet(LaneEntity::new);
            boolean changed = existing.isEmpty()
                    || !Objects.equals(lane.keycloakId, user.id())
                    || !Objects.equals(lane.username, user.username())
                    || !Objects.equals(lane.firstName, user.firstName())
                    || !Objects.equals(lane.lastName, user.lastName())
                    || !Objects.equals(lane.email, user.email())
                    || lane.active != user.enabled();
            lane.keycloakId = user.id();
            lane.username = user.username();
            lane.firstName = user.firstName();
            lane.lastName = user.lastName();
            lane.email = user.email();
            lane.active = user.enabled();
            lane.syncedAt = now;
            if (existing.isEmpty()) {
                lanes.persist(lane);
            }
            seen.add(lane.id);
            if (changed) {
                changes++;
            }
        }
        for (LaneEntity lane : lanes.listAll()) {
            if (!seen.contains(lane.id) && lane.active) {
                lane.active = false;
                changes++;
            }
        }
        changes += merge();
        changes += laneColors.assign();
        if (changes > 0) {
            boardChanged.fire(new BoardChanged("lane sync"));
        }
        return changes;
    }

    /**
     * Recomputes which lanes are secondary accounts of a person and points them to the main lane. Candidates are
     * active lanes with a first and last name and an e-mail domain from the merge list; the main account has the
     * earliest domain, then the lowest lane id. Cards follow a lane when its merge starts.
     */
    private int merge() {
        List<String> domains = mergeDomains.list();
        List<LaneEntity> all = lanes.listAll();
        Map<String, List<LaneEntity>> byPerson = new HashMap<>();
        for (LaneEntity lane : all) {
            String key = PersonKey.of(lane.firstName, lane.lastName);
            String domain = PersonKey.domain(lane.email);
            if (lane.active && key != null && domain != null && domains.contains(domain)) {
                byPerson.computeIfAbsent(key, k -> new ArrayList<>()).add(lane);
            }
        }
        Map<Long, LaneEntity> mainById = new HashMap<>();
        Comparator<LaneEntity> mainFirst = Comparator
                .comparingInt((LaneEntity lane) -> domains.indexOf(PersonKey.domain(lane.email)))
                .thenComparing(lane -> lane.id);
        for (List<LaneEntity> accounts : byPerson.values()) {
            if (accounts.size() > 1) {
                accounts.sort(mainFirst);
                LaneEntity main = accounts.getFirst();
                accounts.subList(1, accounts.size()).forEach(secondary -> mainById.put(secondary.id, main));
            }
        }
        int changes = 0;
        for (LaneEntity lane : all) {
            LaneEntity main = mainById.get(lane.id);
            Long before = lane.mergedInto == null ? null : lane.mergedInto.id;
            if (!Objects.equals(before, main == null ? null : main.id)) {
                lane.mergedInto = main;
                changes++;
                if (main != null) {
                    LOG.infof("Lane %s merged into %s", lane.username, main.username);
                    laneMerged.fire(new LaneMerged(lane, main));
                } else {
                    LOG.infof("Lane %s no longer merged", lane.username);
                }
            }
        }
        return changes;
    }

    private void refreshPersonAccounts() {
        Map<String, PersonAccounts.MainAccount> mainBySecondary = QuarkusTransaction.requiringNew().call(() -> {
            Map<String, PersonAccounts.MainAccount> result = new HashMap<>();
            lanes.list("mergedInto is not null").forEach(lane -> result.put(lane.username,
                    new PersonAccounts.MainAccount(lane.mergedInto.username, lane.mergedInto.displayName(),
                            lane.mergedInto.email)));
            return result;
        });
        personAccounts.replace(mainBySecondary);
    }
}
