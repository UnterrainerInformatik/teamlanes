package at.elitezettl.kanban.card;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.board.BoardAccess;
import at.elitezettl.kanban.board.BoardName;
import at.elitezettl.kanban.board.BoardRepository;
import at.elitezettl.kanban.board.BoardVisibility;
import at.elitezettl.kanban.board.DefaultBoard;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.lane.LaneService;
import at.elitezettl.kanban.live.BoardChanged;
import at.elitezettl.kanban.personal.PersonalLabels;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * All card writes. Every write that changes positions locks the board first and leaves the positions of every lane
 * dense ({@code 0 .. n-1}). Cards of a protected board the caller may not see do not exist for the caller (404), and a
 * card of a protected board goes only to a holder of its role.
 */
@ApplicationScoped
public class CardService {

    /** Query value of {@code assignee} for cards in lane {@code Offen}. */
    public static final String OPEN_LANE_QUERY = "offen";

    /** Smallest and largest page size of {@link #listDone}. */
    public static final int DONE_LIMIT_MIN = 1;
    public static final int DONE_LIMIT_MAX = 200;

    /** Lane {@code Offen} first, then the person lanes in lane order, each in position order. */
    public static final Comparator<CardEntity> BOARD_ORDER = Comparator
            .comparing((CardEntity card) -> card.lane, Comparator.nullsFirst(LaneService.LANE_ORDER))
            .thenComparing(card -> card.position)
            .thenComparing(card -> card.id);

    @Inject
    CardRepository cards;

    @Inject
    LaneRepository lanes;

    @Inject
    LaneService laneService;

    @Inject
    DefaultBoard defaultBoard;

    @Inject
    BoardLock boardLock;

    @Inject
    BoardRepository boardRepository;

    @Inject
    BoardAccess boardAccess;

    @Inject
    CurrentUser currentUser;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    @Inject
    CardReadRepository reads;

    @Inject
    PersonalLabels personalLabels;

    @Inject
    Event<BoardChanged> boardChanged;

    @Inject
    Event<ReadMarked> readMarked;

    @Inject
    Event<CardNotice> cardNotice;

    /**
     * Creates an open card in its priority block, placed by due date (after cards due the same day); without a due
     * date it gets the default deadline (see {@link CardRules#defaultDueDate}). A parked card gets none and goes into
     * the parked block by creation time.
     */
    @Transactional
    public CardDto create(CreateCardRequest request) {
        if (request.removedStaleAfterDays() != null) {
            throw CardRules.staleAfterDaysRemoved();
        }
        String text = CardRules.validText(request.text());
        LocalDate dueDate = CardRules.validDueDate(request.dueDate());
        CardPriority priority = CardRules.validPriority(request.priority());
        String board = defaultBoard.orDefault(request.board());
        boardAccess.checkVisible(boardAccess.caller(), board);
        LaneEntity lane = laneService.resolveAssignee(request.assignee(), "assignee");
        boardAccess.checkAssignee(board, lane);
        if (priority == CardPriority.PARKED) {
            CardRules.checkParked(dueDate);
        } else if (dueDate == null) {
            dueDate = CardRules.defaultDueDate(today());
        }
        boardLock.acquire();
        boardRepository.ensure(board);
        CardEntity card = new CardEntity();
        card.setText(text);
        card.dueDate = dueDate;
        card.priority = priority;
        card.board = board;
        card.lane = lane;
        contentChanged(card);
        List<CardEntity> laneCards = cards.openInLane(lane);
        card.position = laneCards.size();
        cards.persist(card);
        laneCards.add(insertIndex(laneCards, card), card);
        renumber(laneCards);
        notice(card, null, Set.of());
        changed("card created");
        return toDto(card);
    }

    @Transactional
    public CardDto get(long id) {
        return toDto(find(id));
    }

    /**
     * Open cards in board order, optionally of one lane and of one board, without the cards of boards the caller may
     * not see.
     *
     * @param assignee a user name, {@link #OPEN_LANE_QUERY} for {@code Offen}, or {@code null} for all
     * @param board    a board name, or {@code null} for all boards
     * @throws ApiException 404 naming board for a protected board the caller may not see
     */
    @Transactional
    public List<CardDto> list(String assignee, String board) {
        String onlyBoard = board == null ? null : BoardName.valid(board);
        BoardVisibility visibility = boardAccess.caller();
        if (onlyBoard != null) {
            boardAccess.checkVisible(visibility, onlyBoard);
        }
        List<CardEntity> found;
        if (assignee == null || assignee.isBlank()) {
            found = cards.allOpen().stream().sorted(BOARD_ORDER).toList();
        } else if (OPEN_LANE_QUERY.equalsIgnoreCase(assignee)) {
            found = cards.openInLane(null);
        } else {
            found = lanes.findByUsername(assignee)
                    .map(LaneEntity::mainLane)
                    .map(cards::openInLane)
                    .orElse(List.of());
        }
        return toDtos(found.stream()
                .filter(card -> onlyBoard == null ? visibility.canSee(card.board) : card.board.equals(onlyBoard))
                .toList());
    }

    /**
     * One page of done cards, the most recently finished first, with the number of all matching ones. Every argument
     * is optional ({@code null} or blank for any) and they combine with AND. Cards of boards the caller may not see
     * are never listed nor counted.
     *
     * @param board        a board name
     * @param createdBy    the user name of the creator
     * @param assignee     the user name of the person whose lane the card was in when it was finished (a secondary
     *                     account counting as its main account), or {@link #OPEN_LANE_QUERY} for {@code Offen}
     * @param query        words that must all occur in the text, case-insensitive, as plain substrings
     * @param from         first day the card was finished on, {@code YYYY-MM-DD} in the board's time zone
     * @param to           last day the card was finished on, included
     * @param limit        page size, {@value #DONE_LIMIT_MIN} to {@value #DONE_LIMIT_MAX}
     * @param offset       cards to skip, 0 or more; blank for 0
     * @param defaultLimit page size for a blank {@code limit}
     * @throws ApiException 400 naming {@code board}, {@code from}, {@code to}, {@code limit} or {@code offset}
     */
    @Transactional
    public DoneCardsDto listDone(String board, String createdBy, String assignee, String query, String from,
            String to, String limit, String offset, int defaultLimit) {
        String onlyBoard = isBlank(board) ? null : BoardName.valid(board.strip());
        LocalDate fromDay = day(from, "from");
        LocalDate toDay = day(to, "to");
        if (fromDay != null && toDay != null && fromDay.isAfter(toDay)) {
            throw ApiException.badRequest("from", "from must not be after to.");
        }
        int pageSize = number(limit, "limit", DONE_LIMIT_MIN, DONE_LIMIT_MAX, defaultLimit);
        int skip = number(offset, "offset", 0, Integer.MAX_VALUE, 0);
        boolean openLane = false;
        LaneEntity lane = null;
        boolean noMatch = false;
        if (!isBlank(assignee)) {
            if (OPEN_LANE_QUERY.equalsIgnoreCase(assignee.strip())) {
                openLane = true;
            } else {
                lane = lanes.findByUsername(assignee.strip()).map(LaneEntity::mainLane).orElse(null);
                noMatch = lane == null;
            }
        }
        List<String> words = isBlank(query) ? List.of()
                : List.of(query.strip().toLowerCase(Locale.ROOT).split("\\s+"));
        DoneCardFilter filter = new DoneCardFilter(onlyBoard, boardAccess.caller().hidden(),
                isBlank(createdBy) ? null : createdBy.strip(), openLane, lane, noMatch, words, fromDay == null ? null : fromDay.atStartOfDay(zone).toInstant(),
                toDay == null ? null : toDay.plusDays(1).atStartOfDay(zone).toInstant());
        return new DoneCardsDto(toDtos(cards.done(filter, pageSize, skip)), cards.countDone(filter));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static LocalDate day(String value, String field) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest(field, field + " must be a date YYYY-MM-DD.");
        }
    }

    private static int number(String value, String field, int min, int max, int fallback) {
        if (isBlank(value)) {
            return fallback;
        }
        try {
            int number = Integer.parseInt(value.strip());
            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException e) {
            // answered below with the same message as a number out of range
        }
        throw ApiException.badRequest(field, max == Integer.MAX_VALUE
                ? field + " must be a whole number of " + min + " or more."
                : field + " must be a whole number from " + min + " to " + max + ".");
    }

    /**
     * Changes {@code text}, {@code dueDate}, {@code priority} and {@code assignee} when present in the body. All fields
     * are validated before any is applied; the removed {@code staleAfterDays} is answered with 400. {@code dueDate:
     * null} resets the due date to the default deadline counted from today. A resulting priority {@code parked} takes
     * no due date and drops it; leaving {@code parked} gives a fresh deadline, the due date sent or the default one. A
     * different assignee or priority moves the open card into that lane or block, like a move without position;
     * otherwise lane and position stay. Only a real change of text, priority or due date counts as a content change
     * for the read marks; an autosave with the stored values does not.
     */
    @Transactional
    public CardDto patch(long id, JsonNode body) {
        CardEntity card = find(id);
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest("body", "The body must be a JSON object.");
        }
        if (body.has("staleAfterDays")) {
            throw CardRules.staleAfterDaysRemoved();
        }
        String text = null;
        if (body.has("text")) {
            JsonNode value = body.get("text");
            text = CardRules.validText(value.isTextual() ? value.asText() : null);
        }
        boolean hasDueDate = body.has("dueDate");
        LocalDate dueDate = null;
        if (hasDueDate) {
            JsonNode value = body.get("dueDate");
            if (!value.isNull() && !value.isTextual()) {
                throw CardRules.dueDateError();
            }
            dueDate = value.isNull() ? null : CardRules.validDueDate(value.asText());
        }
        CardPriority priority = null;
        if (body.has("priority")) {
            JsonNode value = body.get("priority");
            if (!value.isNull() && !value.isTextual()) {
                throw CardRules.priorityError();
            }
            priority = CardRules.validPriority(value.isNull() ? null : value.asText());
        }
        CardPriority resultingPriority = priority != null ? priority : card.priority;
        LocalDate newDueDate;
        if (resultingPriority == CardPriority.PARKED) {
            CardRules.checkParked(dueDate);
            newDueDate = null;
        } else if (card.priority == CardPriority.PARKED || hasDueDate) {
            newDueDate = dueDate != null ? dueDate : CardRules.defaultDueDate(today());
        } else {
            newDueDate = card.dueDate;
        }
        boolean hasAssignee = body.has("assignee");
        LaneEntity target = null;
        if (hasAssignee) {
            target = resolveTarget(body.get("assignee"));
            if (card.done) {
                throw ApiException.conflict("Card " + id + " is done; reopen it before assigning it.");
            }
        }
        Set<NoticeKind> kinds = EnumSet.noneOf(NoticeKind.class);
        if (text != null && !text.equals(card.text)) {
            kinds.add(NoticeKind.TEXT);
        }
        if (!Objects.equals(newDueDate, card.dueDate)) {
            kinds.add(NoticeKind.DUE);
        }
        if (priority != null && priority != card.priority) {
            kinds.add(NoticeKind.PRIORITY);
        }
        boolean edited = !kinds.isEmpty();
        LaneEntity before = card.lane;
        Content previous = Content.of(card);
        if (text != null) {
            card.setText(text);
        }
        if (edited) {
            contentChanged(card);
        }
        card.dueDate = newDueDate;
        boolean reprioritized = priority != null && priority != card.priority;
        if (reprioritized) {
            card.priority = priority;
        }
        boolean moved = hasAssignee && !sameLane(card.lane, target);
        if (moved) {
            boardAccess.checkAssignee(card.board, target);
        }
        if (!card.done && (moved || reprioritized)) {
            place(card, moved ? target : card.lane, null, null);
        }
        if (!card.done) {
            notice(card, previous, before, card.lane, kinds);
        }
        changed(moved ? "card edited and moved" : "card edited");
        return flushedDto(card);
    }

    @Transactional
    public void delete(long id) {
        CardEntity card = find(id);
        boardLock.acquire();
        boolean wasOpen = !card.done;
        LaneEntity lane = card.lane;
        cards.delete(card);
        if (wasOpen) {
            notice(card, lane, lane, Set.of(NoticeKind.DELETED));
            cards.flush();
            renumber(cards.openInLane(lane));
        }
        changed("card deleted");
    }

    /**
     * Moves an open card into a lane, at {@code position} of the lane as board {@code board} shows it or, without a
     * position, by due date, within the card's group on that board and its priority block. The card's own board never
     * changes.
     *
     * @param body {@code assignee} (required, user name or {@code null} for {@code Offen}), {@code position}
     *             (optional, zero-based, beyond the end means the end), {@code board} (optional, the board whose view
     *             the position refers to; default the card's own board)
     * @return the board the position referred to, whose snapshot the caller answers with
     */
    @Transactional
    public String move(long id, JsonNode body) {
        CardEntity card = find(id);
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest("body", "The body must be a JSON object.");
        }
        if (!body.has("assignee") || !(body.get("assignee").isNull() || body.get("assignee").isTextual())) {
            throw assigneeError();
        }
        Integer position = null;
        if (body.has("position") && !body.get("position").isNull()) {
            JsonNode value = body.get("position");
            if (!value.isInt() || value.asInt() < 0) {
                throw ApiException.badRequest("position", "position must be a whole number of 0 or more.");
            }
            position = value.asInt();
        }
        String view = card.board;
        if (body.has(BoardName.FIELD) && !body.get(BoardName.FIELD).isNull()) {
            JsonNode value = body.get(BoardName.FIELD);
            view = BoardName.valid(value.isTextual() ? value.asText() : "");
            boardAccess.checkVisible(boardAccess.caller(), view);
        }
        LaneEntity target = resolveTarget(body.get("assignee"));
        if (card.done) {
            throw ApiException.conflict("Card " + id + " is done; reopen it before moving it.");
        }
        if (!sameLane(card.lane, target)) {
            boardAccess.checkAssignee(card.board, target);
        }
        LaneEntity before = card.lane;
        place(card, target, position, view);
        notice(card, before, Set.of());
        changed("card moved");
        return view;
    }

    /**
     * Puts an open card into {@code target} at {@code position} of the lane as board {@code view} shows it or, without
     * a position, by due date and age, keeping both lanes dense. The card always lands within its priority block; a
     * position outside it is taken as the nearest end of the block.
     *
     * @param view board the position refers to, or {@code null} when there is no position
     */
    private void place(CardEntity card, LaneEntity target, Integer position, String view) {
        boardLock.acquire();
        List<CardEntity> source = cards.openInLane(card.lane);
        source.removeIf(other -> other.id.equals(card.id));
        renumber(source);
        List<CardEntity> destination = sameLane(card.lane, target) ? source : cards.openInLane(target);
        destination.removeIf(other -> other.id.equals(card.id));
        int index = position == null ? insertIndex(destination, card) : viewIndex(destination, card, position, view);
        destination.add(index, card);
        card.lane = target;
        renumber(destination);
    }

    /**
     * Index in the lane order for a card dropped at {@code position} of the lane as board {@code view} shows it: the
     * view puts the cards of {@code view} first, then the others (see the board snapshot), so the position is clamped
     * to the card's group and its priority block within it. The card then goes directly before the card that follows
     * it in its group, or directly after the one before it when it is the last of its group; the other cards keep
     * their relative order, so every other board's view of the lane stays as it was.
     *
     * @param laneCards the open cards of the target lane in lane order, without the card
     */
    static int viewIndex(List<CardEntity> laneCards, CardEntity card, int position, String view) {
        boolean ownGroup = card.board.equals(view);
        List<CardEntity> group = new ArrayList<>();
        int before = 0;
        for (CardEntity other : laneCards) {
            if (other.board.equals(view) == ownGroup) {
                group.add(other);
            } else if (!ownGroup) {
                before++;
            }
        }
        if (group.isEmpty()) {
            return insertIndex(laneCards, card);
        }
        int inGroup = Math.clamp((long) position - before, blockStart(group, card.priority),
                blockEnd(group, card.priority));
        int index = inGroup < group.size()
                ? laneCards.indexOf(group.get(inGroup))
                : laneCards.indexOf(group.get(inGroup - 1)) + 1;
        return Math.clamp(index, blockStart(laneCards, card.priority), blockEnd(laneCards, card.priority));
    }

    /** The lane of an {@code assignee} value: a user name of an active lane, or JSON {@code null} for Offen. */
    private LaneEntity resolveTarget(JsonNode assignee) {
        if (!assignee.isNull() && !assignee.isTextual()) {
            throw assigneeError();
        }
        return laneService.resolveAssignee(assignee.isNull() ? null : assignee.asText(), "assignee");
    }

    private static ApiException assigneeError() {
        return ApiException.badRequest("assignee",
                "assignee is required: a user name from GET /api/lanes, or null for lane Offen.");
    }

    @Transactional
    public CardDto done(long id) {
        CardEntity card = find(id);
        if (card.done) {
            throw ApiException.conflict("Card " + id + " is already done.");
        }
        boardLock.acquire();
        LaneEntity lane = card.lane;
        card.done = true;
        card.doneAt = now();
        card.doneBy = currentUser.username();
        card.lastLane = lane;
        card.lane = null;
        card.position = null;
        cards.flush();
        renumber(cards.openInLane(lane));
        notice(card, lane, lane, Set.of(NoticeKind.DONE));
        changed("card done");
        return flushedDto(card);
    }

    @Transactional
    public CardDto reopen(long id) {
        CardEntity card = find(id);
        if (!card.done) {
            throw ApiException.conflict("Card " + id + " is open; only done cards can be reopened.");
        }
        boardLock.acquire();
        LaneEntity last = card.lastLane == null ? null : card.lastLane.mainLane();
        LaneEntity target = last != null && last.active ? last : null;
        List<CardEntity> destination = cards.openInLane(target);
        card.done = false;
        card.doneAt = null;
        card.doneBy = null;
        card.lastLane = null;
        card.lane = target;
        contentChanged(card);
        destination.add(insertIndex(destination, card), card);
        renumber(destination);
        notice(card, target, target, Set.of(NoticeKind.REOPENED));
        changed("card reopened");
        return flushedDto(card);
    }

    /**
     * Records that the caller read the card now, open or done. Leaves the card row and its audit fields alone. An
     * anonymous caller (open mode) records nothing.
     */
    @Transactional
    public void markRead(long id) {
        find(id);
        String username = currentUser.username();
        if (username == null) {
            return;
        }
        reads.markRead(id, username, now());
        readMarked.fire(new ReadMarked(username));
    }

    /** The card, when the caller may see it. */
    private CardEntity find(long id) {
        CardEntity card = cards.findById(id);
        if (card == null || !boardAccess.caller().canSee(card.board)) {
            throw ApiException.notFound("Card " + id + " does not exist.");
        }
        return card;
    }

    /** Default order within the high and the normal block: earlier due date first, then older first. */
    private static final Comparator<CardEntity> DUE_ORDER = Comparator
            .comparing((CardEntity card) -> card.dueDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(card -> card.createdAt)
            .thenComparing(card -> card.id);

    /** Default order within the parked block: older first. */
    private static final Comparator<CardEntity> AGE_ORDER = Comparator
            .comparing((CardEntity card) -> card.createdAt)
            .thenComparing(card -> card.id);

    /**
     * Index within the card's priority block before the first card that comes after {@code card} in the block's
     * default order (by due date and creation time, parked cards by creation time), or the end of the block.
     */
    private static int insertIndex(List<CardEntity> laneCards, CardEntity card) {
        Comparator<CardEntity> order = card.priority == CardPriority.PARKED ? AGE_ORDER : DUE_ORDER;
        int end = blockEnd(laneCards, card.priority);
        for (int i = blockStart(laneCards, card.priority); i < end; i++) {
            if (order.compare(laneCards.get(i), card) > 0) {
                return i;
            }
        }
        return end;
    }

    /** First index of the block of {@code priority}: the number of cards in the blocks above it. */
    static int blockStart(List<CardEntity> laneCards, CardPriority priority) {
        return (int) laneCards.stream().filter(card -> card.priority.block() < priority.block()).count();
    }

    /** Index after the last card of the block of {@code priority}: the cards in it and in the blocks above it. */
    static int blockEnd(List<CardEntity> laneCards, CardPriority priority) {
        return (int) laneCards.stream().filter(card -> card.priority.block() <= priority.block()).count();
    }

    private static void renumber(List<CardEntity> laneCards) {
        for (int i = 0; i < laneCards.size(); i++) {
            laneCards.get(i).position = i;
        }
    }

    private static boolean sameLane(LaneEntity a, LaneEntity b) {
        return a == null ? b == null : b != null && a.id.equals(b.id);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    /** Stamps a content change by the caller, the base of every other user's {@code unread}. */
    private void contentChanged(CardEntity card) {
        card.contentChangedAt = now();
        card.contentChangedBy = currentUser.username();
    }

    private CardDto toDto(CardEntity card) {
        return toDtos(List.of(card)).getFirst();
    }

    /**
     * DTOs with {@code unread} for the caller and {@code personalLane}, reading the caller's marks and the personal
     * lanes of all {@code list} in a fixed number of queries.
     */
    private List<CardDto> toDtos(List<CardEntity> list) {
        String username = currentUser.username();
        Map<Long, Instant> readAt = reads.readAt(username, list.stream().map(card -> card.id).toList());
        Map<Long, String> labels = personalLabels.of(list);
        LocalDate today = today();
        return list.stream()
                .map(card -> CardDto.of(card, today, zone, CardRules.unread(card, username, readAt.get(card.id)),
                        labels.get(card.id)))
                .toList();
    }

    /** Flushes first, so the audit listener has set {@code updatedAt} and {@code updatedBy}. */
    private CardDto flushedDto(CardEntity card) {
        cards.flush();
        return toDto(card);
    }

    /**
     * Fires a {@link CardNotice} for a change of {@code card}, now in {@code card.lane}, by the caller, when anybody
     * could be told about it.
     *
     * @param before the lane the card was in before the change ({@code null}: {@code Offen} or a new card)
     */
    private void notice(CardEntity card, LaneEntity before, Set<NoticeKind> kinds) {
        notice(card, before, card.lane, kinds);
    }

    private void notice(CardEntity card, LaneEntity before, LaneEntity after, Set<NoticeKind> kinds) {
        notice(card, Content.of(card), before, after, kinds);
    }

    /**
     * @param previous the card's text, due date and priority before the change; the card holds them after it
     */
    private void notice(CardEntity card, Content previous, LaneEntity before, LaneEntity after,
            Set<NoticeKind> kinds) {
        CardNotice notice = new CardNotice(card.id, card.board, card.title, currentUser.username(),
                currentUser.displayName(), before == null ? null : before.username,
                after == null ? null : after.username, after == null ? null : after.displayName(), kinds,
                previous.text(), card.text, previous.dueDate(), card.dueDate, previous.priority(), card.priority);
        if (notice.worthNoticing()) {
            cardNotice.fire(notice);
        }
    }

    /** The part of a card a notification mail shows and compares. */
    private record Content(String text, LocalDate dueDate, CardPriority priority) {

        static Content of(CardEntity card) {
            return new Content(card.text, card.dueDate, card.priority);
        }
    }

    private void changed(String reason) {
        boardChanged.fire(new BoardChanged(reason));
    }
}
