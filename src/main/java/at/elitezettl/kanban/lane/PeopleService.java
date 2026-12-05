package at.elitezettl.kanban.lane;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.live.BoardChanged;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * The people of an open-mode installation, kept by the server itself as person lanes (instead of {@link LaneSync}).
 * Each has a user name derived once from the display name ({@link PersonSlug}); removing a person makes the lane
 * inactive, as a disabled realm user does in Keycloak mode. In Keycloak mode every write answers {@code 409}.
 */
@ApplicationScoped
public class PeopleService {

    static final String KEYCLOAK_MODE = "People come from Keycloak in this installation; add, rename or remove them "
            + "in the realm.";

    static final String OPEN_MODE_SYNC = "This installation runs without Keycloak (KANBAN_AUTH_MODE=open); people "
            + "are managed with /api/people.";

    /** Longest display name. */
    static final int MAX_NAME_LENGTH = 80;

    /** Prefix of the {@code keycloakId} column of a person kept in the app; it has no realm user. */
    static final String APP_ID_PREFIX = "app:";

    @Inject
    Access access;

    @Inject
    LaneRepository lanes;

    @Inject
    LaneService laneService;

    @Inject
    LaneColors laneColors;

    @Inject
    Clock clock;

    @Inject
    Event<BoardChanged> boardChanged;

    /**
     * Adds a person, or makes the inactive lane of a person with the same display name active again.
     *
     * @throws ApiException 400 for an empty or too long name, 409 when an active person has the name or in Keycloak
     *                      mode
     */
    @Transactional
    public LaneDto add(PersonRequest request) {
        requireOpenMode();
        String displayName = validName(request == null ? null : request.displayName());
        if (activeWithName(displayName, null).isPresent()) {
            throw ApiException.conflict("A person named '" + displayName + "' exists already.");
        }
        LaneEntity lane = lanes.listAll().stream()
                .filter(candidate -> !candidate.active && sameName(candidate, displayName))
                .findFirst()
                .orElse(null);
        boolean created = lane == null;
        if (created) {
            lane = new LaneEntity();
            lane.keycloakId = APP_ID_PREFIX + UUID.randomUUID();
            lane.username = PersonSlug.unique(displayName, username -> lanes.findByUsername(username).isPresent());
        }
        setName(lane, displayName);
        if (request.email() != null) {
            lane.email = email(request.email());
        }
        lane.active = true;
        lane.mergedInto = null;
        lane.syncedAt = clock.instant();
        if (created) {
            lanes.persist(lane);
        }
        laneColors.assign();
        boardChanged.fire(new BoardChanged("person added"));
        return dto(lane);
    }

    /**
     * Changes the display name and/or the e-mail address; the user name stays.
     *
     * @throws ApiException 404 for an unknown user name, 400 for an invalid name, 409 when another active person has
     *                      the name or in Keycloak mode
     */
    @Transactional
    public LaneDto rename(String username, PersonRequest request) {
        requireOpenMode();
        LaneEntity lane = find(username);
        if (request != null && request.displayName() != null) {
            String displayName = validName(request.displayName());
            if (activeWithName(displayName, lane).isPresent()) {
                throw ApiException.conflict("A person named '" + displayName + "' exists already.");
            }
            setName(lane, displayName);
        }
        if (request != null && request.email() != null) {
            lane.email = email(request.email());
        }
        boardChanged.fire(new BoardChanged("person renamed"));
        return dto(lane);
    }

    /**
     * Makes the person's lane inactive: its open cards stay, it takes no new ones. Repeating it changes nothing.
     *
     * @throws ApiException 404 for an unknown user name, 409 in Keycloak mode
     */
    @Transactional
    public void remove(String username) {
        requireOpenMode();
        LaneEntity lane = find(username);
        if (lane.active) {
            lane.active = false;
            boardChanged.fire(new BoardChanged("person removed"));
        }
    }

    private void requireOpenMode() {
        if (!access.isOpen()) {
            throw ApiException.conflict(KEYCLOAK_MODE);
        }
    }

    private LaneEntity find(String username) {
        return (username == null ? Optional.<LaneEntity>empty() : lanes.findByUsername(username))
                .orElseThrow(() -> ApiException.notFound("No person has the user name '" + username + "'."));
    }

    private Optional<LaneEntity> activeWithName(String displayName, LaneEntity except) {
        return lanes.listAll().stream()
                .filter(lane -> lane.active && lane.mergedInto == null && lane != except)
                .filter(lane -> sameName(lane, displayName))
                .findFirst();
    }

    private static boolean sameName(LaneEntity lane, String displayName) {
        return lane.displayName().toLowerCase(Locale.ROOT).equals(displayName.toLowerCase(Locale.ROOT));
    }

    private static String validName(String displayName) {
        String name = displayName == null ? "" : displayName.strip().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw ApiException.badRequest("displayName", "The name must not be empty.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw ApiException.badRequest("displayName",
                    "The name must not be longer than " + MAX_NAME_LENGTH + " characters.");
        }
        return name;
    }

    private static String email(String email) {
        String value = email.strip();
        if (value.length() > 255) {
            throw ApiException.badRequest("email", "The e-mail address must not be longer than 255 characters.");
        }
        return value.isEmpty() ? null : value;
    }

    /** First word as first name, the rest as last name, so that {@link LaneEntity#displayName()} gives the name back. */
    private static void setName(LaneEntity lane, String displayName) {
        int space = displayName.indexOf(' ');
        lane.firstName = space < 0 ? displayName : displayName.substring(0, space);
        lane.lastName = space < 0 ? null : displayName.substring(space + 1);
    }

    private LaneDto dto(LaneEntity lane) {
        lanes.flush();
        List<LaneDto> listed = laneService.list();
        return listed.stream()
                .filter(dto -> lane.username.equals(dto.username()))
                .findFirst()
                .orElseGet(() -> LaneDto.of(lane, laneService.openCardCounts().getOrDefault(lane.id, 0L), null));
    }
}
