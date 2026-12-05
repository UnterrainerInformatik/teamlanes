package at.elitezettl.kanban.board;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import at.elitezettl.kanban.card.BoardLock;
import at.elitezettl.kanban.card.CardDto;
import at.elitezettl.kanban.card.CardEntity;
import at.elitezettl.kanban.card.CardReadRepository;
import at.elitezettl.kanban.card.CardRepository;
import at.elitezettl.kanban.card.CardRules;
import at.elitezettl.kanban.card.CardService;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.lane.LaneDto;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneKind;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.personal.PersonalLabels;
import at.elitezettl.kanban.season.Season;
import at.elitezettl.kanban.season.SeasonService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

/**
 * Builds the view of a board: {@code Offen} always, with the board's unassigned cards only, the caller's own lane (not
 * in the kiosk view), and every other person lane while it holds open cards of the board. A shown person lane holds
 * all its open cards, the board's own first.
 */
@ApplicationScoped
public class BoardService {

    @Inject
    CardRepository cards;

    @Inject
    CardReadRepository reads;

    @Inject
    LaneRepository lanes;

    @Inject
    EntityManager em;

    @Inject
    SeasonService seasons;

    @Inject
    PersonalLabels personalLabels;

    @Inject
    BoardRepository boardRepository;

    @Inject
    BoardLock boardLock;

    @Inject
    Event<BoardChanged> boardChanged;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    /**
     * @param username the user {@code unread} and {@code unreadCardCount} are computed for (main account), whose lane
     *                 is shown unless {@code kiosk}
     * @param board    a valid board name (see {@link BoardName})
     * @param kiosk    the wall screen's view: no own lane
     */
    @Transactional
    public BoardDto snapshot(String username, String board, boolean kiosk) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        List<CardEntity> open = cards.allOpen().stream().sorted(CardService.BOARD_ORDER).toList();
        boolean focus = open.stream().anyMatch(card -> card.board.equals(board));
        LaneEntity own = kiosk || username == null ? null
                : lanes.findByUsername(username).map(LaneEntity::mainLane).filter(lane -> lane.active).orElse(null);
        Map<Long, Instant> readAt = reads.readAt(username, open.stream().map(card -> card.id).toList());
        Map<Long, String> labels = personalLabels.of(open);

        // Offen (key null), the own lane, then the person lanes with cards of the board: the cards come in lane order
        Map<Long, LaneEntity> shown = new LinkedHashMap<>();
        shown.put(null, null);
        if (own != null) {
            shown.put(own.id, own);
        }
        open.stream()
                .filter(card -> card.lane != null && card.board.equals(board))
                .forEach(card -> shown.putIfAbsent(card.lane.id, card.lane));
        Map<Long, List<CardDto>> boardCards = new LinkedHashMap<>();
        Map<Long, List<CardDto>> foreignCards = new LinkedHashMap<>();
        shown.keySet().forEach(laneId -> {
            boardCards.put(laneId, new ArrayList<>());
            foreignCards.put(laneId, new ArrayList<>());
        });
        long overdue = 0;
        long unread = 0;
        for (CardEntity card : open) {
            Long laneId = card.lane == null ? null : card.lane.id;
            if (!shown.containsKey(laneId) || laneId == null && !card.board.equals(board)) {
                // Offen is per board: unassigned cards of other boards are neither shown nor counted
                continue;
            }
            CardDto dto = CardDto.of(card, today, zone, CardRules.unread(card, username, readAt.get(card.id)),
                    labels.get(card.id)).shownOn(board);
            (dto.foreign() ? foreignCards : boardCards).get(laneId).add(dto);
            if (focus && dto.foreign()) {
                continue;
            }
            if (dto.overdue()) {
                overdue++;
            }
            if (dto.unread()) {
                unread++;
            }
        }
        List<BoardLaneDto> result = new ArrayList<>();
        shown.forEach((laneId, lane) -> {
            List<CardDto> laneCards = new ArrayList<>(boardCards.get(laneId));
            laneCards.addAll(foreignCards.get(laneId));
            long count = focus ? boardCards.get(laneId).size() : laneCards.size();
            result.add(lane == null
                    ? new BoardLaneDto(LaneKind.OPEN, null, null, null, LaneDto.OPEN_DISPLAY_NAME, null, true, null,
                            count, laneCards)
                    : new BoardLaneDto(LaneKind.PERSON, lane.username, lane.firstName, lane.lastName,
                            lane.displayName(), lane.email, lane.active, lane.colorIndex, count, laneCards));
        });
        return new BoardDto(board, focus, result, overdue, unread, seasons.current(today).map(Season::id).orElse(null),
                now);
    }

    /**
     * Every stored board, also those without open cards, by name.
     *
     * @param username the caller (main account), whose open cards per board are counted; {@code null} for a caller
     *                 without a person, who then has none
     */
    @Transactional
    public List<BoardSummaryDto> boards(String username) {
        Map<String, long[]> counts = openCounts(username);
        return em.createQuery("select b.name from BoardEntity b order by b.name", String.class).getResultList()
                .stream()
                .map(name -> summary(name, counts.getOrDefault(name, new long[2])))
                .toList();
    }

    /**
     * Stores the board {@code name} unless it exists.
     *
     * @param name a board name from the path, checked here
     * @return whether it was created, and its summary for {@code username}
     */
    @Transactional
    public Created create(String username, String name) {
        String board = BoardName.valid(name);
        boardLock.acquire();
        boolean created = boardRepository.ensure(board);
        if (created) {
            boardChanged.fire(new BoardChanged("board created"));
        }
        return new Created(created, summary(board, openCounts(username).getOrDefault(board, new long[2])));
    }

    /**
     * Deletes a board without open cards. Its done cards keep their board name.
     *
     * @param name a board name from the path, checked here
     * @throws ApiException 409 for the default board or while the board has open cards, 404 when it is not stored
     */
    @Transactional
    public void delete(String name) {
        String board = BoardName.valid(name);
        boardLock.acquire();
        BoardEntity entity = boardRepository.findById(board);
        if (entity == null) {
            throw ApiException.notFound("There is no board '" + board + "'.");
        }
        if (BoardName.DEFAULT.equals(board)) {
            throw new ApiException(409, "The default board cannot be deleted.",
                    Map.of(BoardName.FIELD, "The default board " + BoardName.DEFAULT + " cannot be deleted."));
        }
        if (cards.count("board = ?1 and done = false", board) > 0) {
            throw new ApiException(409, "The board still has open cards.",
                    Map.of(BoardName.FIELD, "Board " + board + " still has open cards; only an empty board can be "
                            + "deleted."));
        }
        boardRepository.delete(entity);
        boardChanged.fire(new BoardChanged("board deleted"));
    }

    /** Open cards per board and, of them, those of {@code username}: {@code [open, mine]} by board name. */
    private Map<String, long[]> openCounts(String username) {
        Map<String, long[]> counts = new HashMap<>();
        em.createQuery("select c.board, count(c), sum(case when l.username = :me then 1 else 0 end) "
                + "from CardEntity c left join c.lane l where c.done = false group by c.board", Object[].class)
                .setParameter("me", username == null ? "" : username)
                .getResultList()
                .forEach(row -> counts.put((String) row[0],
                        new long[] { (Long) row[1], ((Number) row[2]).longValue() }));
        return counts;
    }

    private static BoardSummaryDto summary(String name, long[] counts) {
        return new BoardSummaryDto(name, counts[0], counts[1], counts[0] == 0 && !BoardName.DEFAULT.equals(name));
    }

    /** The answer of {@link #create}: {@code created} is {@code false} when the board existed already. */
    public record Created(boolean created, BoardSummaryDto board) {
    }
}
