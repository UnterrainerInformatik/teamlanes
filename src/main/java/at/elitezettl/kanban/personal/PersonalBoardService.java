package at.elitezettl.kanban.personal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.board.BoardAccess;
import at.elitezettl.kanban.board.BoardName;
import at.elitezettl.kanban.board.BoardVisibility;
import at.elitezettl.kanban.card.BoardLock;
import at.elitezettl.kanban.card.CardDto;
import at.elitezettl.kanban.card.CardEntity;
import at.elitezettl.kanban.card.CardReadRepository;
import at.elitezettl.kanban.card.CardRules;
import at.elitezettl.kanban.card.CardService;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.language.DefaultLanguage;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.live.PersonalBoardChanged;
import at.elitezettl.kanban.season.Season;
import at.elitezettl.kanban.season.SeasonService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

/**
 * The personal boards. Placements are derived lazily: every operation first <em>reconciles</em> the owner's board
 * (drops places of cards that are done, deleted or assigned to someone else, appends the owner's unplaced open cards
 * to the end of the inbox in team lane order) and writes the result back in the same transaction, so the rules of
 * "placement follows the assignment" hold without hooks in the card code. Every operation takes the board lock, so
 * concurrent reconciliations cannot place a card twice. Positions are dense per lane, lanes dense per owner. Cards of
 * protected boards the owner may not see (a role they lost) keep their place but are left out of every answer.
 */
@ApplicationScoped
public class PersonalBoardService {

    @Inject
    PersonalLaneRepository lanes;

    @Inject
    PersonalCardPlaceRepository places;

    @Inject
    LaneRepository teamLanes;

    @Inject
    CardReadRepository reads;

    @Inject
    BoardLock boardLock;

    @Inject
    DefaultLanguage defaultLanguage;

    @Inject
    BoardAccess boardAccess;

    @Inject
    EntityManager em;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    @Inject
    SeasonService seasons;

    @Inject
    Event<BoardChanged> boardChanged;

    @Inject
    Event<PersonalBoardChanged> personalBoardChanged;

    /** A lane with its cards in personal order, after reconciliation. */
    private record LaneCards(PersonalLaneEntity lane, List<PersonalCardPlaceEntity> places) {
    }

    /**
     * The owner's personal board, created with the default lanes on the first call.
     *
     * @param owner          main-account user name of the caller, {@code null} for a caller without a person
     * @param acceptLanguage the request's {@code Accept-Language}, for the default lane names
     * @param board          a board name to limit the cards to, or {@code null} for all boards
     */
    @Transactional
    public PersonalBoardDto snapshot(String owner, String acceptLanguage, String board) {
        String filter = board == null ? null : BoardName.valid(board);
        return toDto(owner, open(owner, acceptLanguage), filter, boardAccess.caller());
    }

    /**
     * The owner's personal board for an open stream: like {@link #snapshot}, but never creates lanes (the stream's
     * connect did that already); without lanes the board has none.
     *
     * @param visibility what the stream's owner may see, from the roles the stream was opened with
     */
    @Transactional
    public PersonalBoardDto streamSnapshot(String owner, String board, BoardVisibility visibility) {
        return toDto(owner, open(owner, null, false), board, visibility);
    }

    /**
     * Adds a lane at the end. Like every change, answers with the personal board limited to {@code filter} (a board
     * name, or {@code null} for all boards).
     */
    @Transactional
    public PersonalBoardDto addLane(String owner, String acceptLanguage, String filter, JsonNode body) {
        List<LaneCards> board = open(owner, acceptLanguage);
        String name = validName(body);
        checkUnique(board, name, null);
        PersonalLaneEntity lane = new PersonalLaneEntity();
        lane.owner = owner;
        lane.name = name;
        lane.position = board.size();
        lanes.persist(lane);
        board.add(new LaneCards(lane, new ArrayList<>()));
        return changed(owner, board, filter);
    }

    /** Renames and/or moves a lane; the other lanes close up. */
    @Transactional
    public PersonalBoardDto patchLane(String owner, String acceptLanguage, String filter, long id, JsonNode body) {
        List<LaneCards> board = open(owner, acceptLanguage);
        LaneCards target = lane(board, id);
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest("body", "The body must be a JSON object.");
        }
        String name = body.has("name") ? validName(body) : null;
        Integer position = null;
        if (body.has("position")) {
            JsonNode value = body.get("position");
            if (!value.isInt() || value.asInt() < 0) {
                throw ApiException.badRequest("position", "position must be a whole number of 0 or more.");
            }
            position = value.asInt();
        }
        if (name == null && position == null) {
            throw ApiException.badRequest("name", "Send name and/or position.");
        }
        if (name != null) {
            checkUnique(board, name, target.lane().id);
            target.lane().name = name;
        }
        if (position != null) {
            board.remove(target);
            board.add(Math.min(position, board.size()), target);
            renumberLanes(board);
        }
        return changed(owner, board, filter);
    }

    /** Deletes a lane; its cards go, in their order, to the end of the first remaining lane. */
    @Transactional
    public PersonalBoardDto deleteLane(String owner, String acceptLanguage, String filter, long id) {
        List<LaneCards> board = open(owner, acceptLanguage);
        LaneCards target = lane(board, id);
        if (board.size() == 1) {
            throw ApiException.conflict("The last personal lane cannot be deleted.");
        }
        board.remove(target);
        LaneCards inbox = board.getFirst();
        for (PersonalCardPlaceEntity place : target.places()) {
            place.lane = inbox.lane();
            inbox.places().add(place);
        }
        renumber(inbox);
        renumberLanes(board);
        em.flush();
        lanes.delete(target.lane());
        return changed(owner, board, filter);
    }

    /**
     * Moves a card on the personal board; its team lane, position, board and audit fields stay.
     *
     * @param body {@code laneId} (required) and {@code position} (optional, zero-based, past the end or absent means
     *             the end)
     */
    @Transactional
    public PersonalBoardDto place(String owner, String acceptLanguage, String filter, long cardId, JsonNode body) {
        List<LaneCards> board = open(owner, acceptLanguage);
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest("body", "The body must be a JSON object.");
        }
        JsonNode laneId = body.get("laneId");
        if (laneId == null || !laneId.canConvertToLong() || !laneId.isIntegralNumber()) {
            throw ApiException.badRequest("laneId", "laneId is required: the id of one of your personal lanes.");
        }
        Integer position = position(body.get("position"));
        return place(owner, board, filter, cardId, lane(board, laneId.asLong()), position);
    }

    /**
     * Moves a card to the personal lane named {@code laneName}, matched case-insensitively (for the MCP tool).
     *
     * @param position zero-based, {@code null} for the end
     */
    @Transactional
    public PersonalBoardDto placeByName(String owner, String acceptLanguage, String filter, long cardId,
            String laneName, Integer position) {
        List<LaneCards> board = open(owner, acceptLanguage);
        String wanted = laneName == null ? "" : laneName.strip();
        LaneCards target = board.stream()
                .filter(lane -> lane.lane().name.equalsIgnoreCase(wanted))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("lane", "You have no personal lane '" + wanted
                        + "'. Your lanes: " + String.join(", ", board.stream().map(lane -> lane.lane().name).toList())
                        + "."));
        if (position != null && position < 0) {
            throw ApiException.badRequest("position", "position must be a whole number of 0 or more.");
        }
        return place(owner, board, filter, cardId, target, position);
    }

    private PersonalBoardDto place(String owner, List<LaneCards> board, String filter, long cardId,
            LaneCards target, Integer position) {
        PersonalCardPlaceEntity place = null;
        LaneCards source = null;
        for (LaneCards lane : board) {
            for (PersonalCardPlaceEntity candidate : lane.places()) {
                if (candidate.cardId == cardId) {
                    place = candidate;
                    source = lane;
                }
            }
        }
        if (place == null || !boardAccess.caller().canSee(place.card.board)) {
            throw ApiException.conflict("Card " + cardId + " is not an open card assigned to you.");
        }
        source.places().remove(place);
        renumber(source);
        int index = position == null ? target.places().size() : Math.min(position, target.places().size());
        target.places().add(index, place);
        place.lane = target.lane();
        renumber(target);
        return changed(owner, board, filter);
    }

    /**
     * Locks, creates the default lanes on the first visit and reconciles.
     *
     * @throws ApiException 409 for a caller without a person
     */
    private List<LaneCards> open(String owner, String acceptLanguage) {
        return open(owner, acceptLanguage, true);
    }

    /** @param create whether to create the default lanes when the owner has none */
    private List<LaneCards> open(String owner, String acceptLanguage, boolean create) {
        if (owner == null) {
            throw ApiException.conflict("The personal board belongs to a person: choose who you are first "
                    + "(X-Kanban-Person in open mode).");
        }
        boardLock.acquire();
        List<PersonalLaneEntity> ownLanes = lanes.ofOwner(owner);
        boolean created = false;
        if (ownLanes.isEmpty() && !create) {
            return new ArrayList<>();
        }
        if (ownLanes.isEmpty()) {
            List<String> names = DefaultLaneNames.of(acceptLanguage, defaultLanguage.get());
            ownLanes = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                PersonalLaneEntity lane = new PersonalLaneEntity();
                lane.owner = owner;
                lane.name = names.get(i);
                lane.position = i;
                lanes.persist(lane);
                ownLanes.add(lane);
            }
            created = true;
        }
        List<LaneCards> board = reconcile(owner, ownLanes);
        if (created) {
            // the labels of the owner's cards appear on the team boards
            fire(owner);
        }
        return board;
    }

    /**
     * Drops stale places and appends the owner's unplaced open cards to the inbox in team lane order. A place of
     * another owner is taken over (the card was assigned away and back, or to the owner from someone else) rather than
     * deleted and inserted, since the card id is the key.
     */
    private List<LaneCards> reconcile(String owner, List<PersonalLaneEntity> ownLanes) {
        List<CardEntity> open = openCards(owner);
        Set<Long> openIds = new HashSet<>();
        open.forEach(card -> openIds.add(card.id));
        Map<Long, LaneCards> byLane = new LinkedHashMap<>();
        List<LaneCards> board = new ArrayList<>();
        for (PersonalLaneEntity lane : ownLanes) {
            LaneCards laneCards = new LaneCards(lane, new ArrayList<>());
            byLane.put(lane.id, laneCards);
            board.add(laneCards);
        }
        Map<Long, PersonalCardPlaceEntity> placed = new HashMap<>();
        for (PersonalCardPlaceEntity place : places.ofOwner(owner)) {
            if (openIds.contains(place.cardId) && byLane.containsKey(place.lane.id)) {
                placed.put(place.cardId, place);
            } else {
                places.delete(place);
            }
        }
        Map<Long, PersonalCardPlaceEntity> foreign = new HashMap<>();
        for (PersonalCardPlaceEntity place : places.ofCards(openIds)) {
            if (!owner.equals(place.owner)) {
                foreign.put(place.cardId, place);
            }
        }
        placed.values().stream()
                .sorted(Comparator.comparingInt((PersonalCardPlaceEntity place) -> place.position)
                        .thenComparing(place -> place.cardId))
                .forEach(place -> byLane.get(place.lane.id).places().add(place));
        LaneCards inbox = board.getFirst();
        for (CardEntity card : open) {
            if (placed.containsKey(card.id)) {
                continue;
            }
            PersonalCardPlaceEntity place = foreign.get(card.id);
            if (place == null) {
                place = new PersonalCardPlaceEntity();
                place.card = card;
                place.cardId = card.id;
            }
            place.owner = owner;
            place.lane = inbox.lane();
            place.position = inbox.places().size();
            if (!em.contains(place)) {
                places.persist(place);
            }
            inbox.places().add(place);
        }
        board.forEach(PersonalBoardService::renumber);
        renumberLanes(board);
        return board;
    }

    /** The owner's open cards, on every board and in every account's lane, in team lane order. */
    private List<CardEntity> openCards(String owner) {
        return em.createQuery("select c from CardEntity c join fetch c.lane l left join l.mergedInto m "
                + "where c.done = false and coalesce(m.username, l.username) = :owner", CardEntity.class)
                .setParameter("owner", owner)
                .getResultList().stream()
                .sorted(CardService.BOARD_ORDER)
                .toList();
    }

    private PersonalBoardDto changed(String owner, List<LaneCards> board, String filter) {
        fire(owner);
        em.flush();
        return toDto(owner, board, filter == null ? null : BoardName.valid(filter), boardAccess.caller());
    }

    private void fire(String owner) {
        boardChanged.fire(new BoardChanged("personal board of " + owner + " changed"));
        personalBoardChanged.fire(new PersonalBoardChanged(owner));
    }

    private PersonalBoardDto toDto(String owner, List<LaneCards> board, String filter, BoardVisibility visibility) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        List<Long> ids = board.stream().flatMap(lane -> lane.places().stream()).map(place -> place.cardId).toList();
        Map<Long, Instant> readAt = reads.readAt(owner, ids);
        Set<String> boards = new TreeSet<>();
        List<PersonalLaneDto> result = new ArrayList<>();
        for (LaneCards lane : board) {
            List<CardDto> cards = new ArrayList<>();
            for (PersonalCardPlaceEntity place : lane.places()) {
                CardEntity card = place.card;
                if (!visibility.canSee(card.board)) {
                    continue;
                }
                boards.add(card.board);
                if (filter == null || filter.equals(card.board)) {
                    cards.add(CardDto.of(card, today, zone, CardRules.unread(card, owner, readAt.get(card.id)),
                            lane.lane().name));
                }
            }
            result.add(new PersonalLaneDto(lane.lane().id, lane.lane().name, lane.lane().position, cards));
        }
        Integer colorIndex = teamLanes.findByUsername(owner).map(LaneEntity::mainLane).map(lane -> lane.colorIndex)
                .orElse(null);
        return new PersonalBoardDto(owner, filter, List.copyOf(boards), colorIndex, result,
                seasons.current(today).map(Season::id).orElse(null), now);
    }

    private static LaneCards lane(List<LaneCards> board, long id) {
        return board.stream()
                .filter(lane -> lane.lane().id == id)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("You have no personal lane " + id + "."));
    }

    private static String validName(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest("body", "The body must be a JSON object.");
        }
        JsonNode value = body.get("name");
        String name = value != null && value.isTextual() ? value.asText().strip() : "";
        if (name.isEmpty() || name.length() > PersonalLaneEntity.MAX_NAME_LENGTH) {
            throw ApiException.badRequest("name",
                    "name must be 1 to " + PersonalLaneEntity.MAX_NAME_LENGTH + " characters.");
        }
        return name;
    }

    private static void checkUnique(List<LaneCards> board, String name, Long except) {
        String folded = name.toLowerCase(Locale.ROOT);
        boolean taken = board.stream()
                .anyMatch(lane -> !lane.lane().id.equals(except)
                        && lane.lane().name.toLowerCase(Locale.ROOT).equals(folded));
        if (taken) {
            throw ApiException.conflict("You already have a personal lane named '" + name + "'.");
        }
    }

    private static Integer position(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isInt() || value.asInt() < 0) {
            throw ApiException.badRequest("position", "position must be a whole number of 0 or more.");
        }
        return value.asInt();
    }

    private static void renumber(LaneCards lane) {
        for (int i = 0; i < lane.places().size(); i++) {
            lane.places().get(i).position = i;
        }
    }

    private static void renumberLanes(List<LaneCards> board) {
        for (int i = 0; i < board.size(); i++) {
            board.get(i).lane().position = i;
        }
    }
}
