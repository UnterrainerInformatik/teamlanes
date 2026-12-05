package at.elitezettl.kanban.mcp;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import at.elitezettl.kanban.board.BoardAccess;
import at.elitezettl.kanban.board.BoardService;
import at.elitezettl.kanban.board.BoardSummaryDto;
import at.elitezettl.kanban.card.CardService;
import at.elitezettl.kanban.card.CreateCardRequest;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.lane.LaneDto;
import at.elitezettl.kanban.lane.LaneService;
import at.elitezettl.kanban.lane.PeopleService;
import at.elitezettl.kanban.lane.PersonRequest;
import at.elitezettl.kanban.personal.PersonalBoardService;
import at.elitezettl.kanban.season.SeasonService;
import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import io.quarkiverse.mcp.server.ToolGuardrails;
import io.quarkiverse.mcp.server.ToolResponse;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;

/**
 * The MCP tools: a thin adapter over {@link LaneService}, {@link PeopleService}, {@link CardService} and
 * {@link SeasonService}. Every tool answers with the same JSON
 * the REST API returns; a failure the REST API answers with 4xx becomes a tool error the LLM can read.
 */
public class KanbanTools {

    private static final String ASSIGNEE = "Exact username of a person lane from list_lanes (an e-mail address, or "
            + "a name such as anna-berger on a board without sign-in). ";
    private static final String PERSON = "Exact username of the person from list_lanes.";
    private static final String DISPLAY_NAME = "Full name as shown on the board, such as Lena Gruber (1 to 80 "
            + "characters, unique among the active people).";
    private static final String ID = "Id of the card, as returned by list_cards, get_card or create_card.";
    private static final String DUE_DATE = "The card's one deadline: due date as YYYY-MM-DD, computed from today of "
            + "list_lanes. The card counts as overdue from the day after it. A parked card takes none. ";
    /** Tool error of {@code set_season_extra_dates} for a caller without the admin role. */
    static final String NOT_ADMIN_SEASONS = "Only administrators may change season dates. Nothing was changed. Tell "
            + "the user to ask an administrator of the board.";

    private static final String PRIORITY = "One of normal, high or parked. Set high only when the user calls the work "
            + "urgent or important (dringend, wichtig, sofort); high cards stand at the top of their lane. Set parked "
            + "for work that is not urgent and lies around without a deadline (liegt noch rum, irgendwann, ohne "
            + "Termin); a parked card has no due date, is never overdue and stands at the bottom of its lane. "
            + "Picking a parked card up again (normal or high) gives it a fresh deadline. ";
    private static final String BOARD = "Board name, such as cms, elite or elektrik. ";
    /** Default {@code limit} of {@code list_done_cards}, small to keep the answer short. */
    private static final int DONE_LIMIT = 20;
    private static final String CHECKBOXES = "Write steps or items as checkboxes ('- [ ] step', one per line), above "
            + "all on a parked card: the board shows the card's progress from its ticked checkboxes. ";

    /**
     * The result of {@code list_lanes}: the lanes plus today's date, for turning "bis Freitag" into a date, and the
     * stored boards (also those without open cards), for checking a board name.
     */
    public record LanesResult(LocalDate today, String weekday, String timeZone, List<LaneDto> lanes,
            List<BoardSummaryDto> boards) {
    }

    @Inject
    LaneService laneService;

    @Inject
    CardService cardService;

    @Inject
    Clock clock;

    @Inject
    ZoneId zone;

    @Inject
    ObjectMapper mapper;

    @Inject
    BoardService boardService;

    @Inject
    SeasonService seasonService;

    @Inject
    CurrentUser currentUser;

    @Inject
    PeopleService peopleService;

    @Inject
    PersonalBoardService personalBoard;

    @Inject
    BoardAccess boardAccess;

    @Tool(name = "list_lanes", description = "Lists the lanes of the board: lane Offen (unassigned) first, then one "
            + "lane per active person with username, displayName, firstName, lastName, email and openCardCount. Also "
            + "returns today (YYYY-MM-DD), weekday and timeZone of the board, and boards: every board the user may "
            + "see, also boards without open cards, with name, openCardCount, myOpenCardCount (the caller's open cards "
            + "on it), deletable and role (the role that protects it, null for a public board). Call it before "
            + "creating or assigning a "
            + "card and map the name the user said to an exact username yourself; ask the user when unsure.")
    public ToolResponse listLanes() {
        return call(() -> {
            LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
            List<LaneDto> lanes = laneService.list().stream().filter(LaneDto::active).toList();
            return new LanesResult(today, today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                    zone.getId(), lanes, boardService.boards(currentUser.isAnonymous() ? null : currentUser.username()));
        });
    }

    @Tool(name = "list_cards", description = "Lists open cards in lane order (lane Offen first, then the person "
            + "lanes, each top to bottom), each with its board. Done cards are not listed.")
    public ToolResponse listCards(
            @ToolArg(description = ASSIGNEE + "Use 'offen' for the cards of lane Offen. Omit for all open cards.",
                    required = false) String assignee,
            @ToolArg(description = BOARD + "Omit for the cards of all boards; give it only when the user asks for the "
                    + "cards of one board.", required = false) String board) {
        return call(() -> cardService.list(assignee, blankToNull(board)));
    }

    @Tool(name = "list_done_cards", description = "Lists done cards for questions about finished work (what was "
            + "done, by whom, when), the most recently finished first, as {cards, total}. assignee is the person who "
            + "had the card when it was finished (lastAssignee); from and to are the days the card was finished, both "
            + "included. All arguments are optional and combine. reopen_card brings a card back onto the board.")
    public ToolResponse listDoneCards(
            @ToolArg(description = BOARD + "Omit for the done cards of all boards.", required = false) String board,
            @ToolArg(description = "Exact username of the person who created the card, from list_lanes.",
                    required = false) String createdBy,
            @ToolArg(description = ASSIGNEE + "The person who had the card when it was finished; 'offen' for cards "
                    + "finished in lane Offen.", required = false) String assignee,
            @ToolArg(description = "Words that must all occur in the card text, case-insensitive, parts of words "
                    + "match (kassa finds Kassatausch).", required = false) String query,
            @ToolArg(description = "First day the card was finished on, YYYY-MM-DD, computed from today of "
                    + "list_lanes.", required = false) String from,
            @ToolArg(description = "Last day the card was finished on, YYYY-MM-DD, included.", required = false)
            String to,
            @ToolArg(description = "Most cards to return, 1 to 200; omit for " + DONE_LIMIT + ".", required = false)
            Integer limit) {
        return call(() -> cardService.listDone(board, createdBy, assignee, query, from, to,
                limit == null ? null : limit.toString(), null, DONE_LIMIT));
    }

    @Tool(name = "get_card", description = "Reads one card, open or done, with its full text.")
    public ToolResponse getCard(@ToolArg(description = ID) Long id) {
        return call(() -> cardService.get(id));
    }

    @Tool(name = "create_card", description = "Creates an open card in its lane, placed by due date (high cards on "
            + "top, parked cards at the bottom) and returns it. Without assignee the card goes to lane Offen. Every "
            + "card except a parked one gets a due date; without one it is the creation date plus 7 days.")
    @ToolGuardrails(input = BoardRequired.class)
    public ToolResponse createCard(
            @ToolArg(description = "Card text. First line: a short plain title. Following lines: every fact the "
                    + "assignee needs (who, what, contact). Keep it short. " + CHECKBOXES) String text,
            @ToolArg(description = ASSIGNEE + "Omit for lane Offen (also for 'IT', 'Helpdesk', 'EDV' or 'offen'). "
                    + "Never guess: ask the user when the name does not match exactly one person.",
                    required = false) String assignee,
            @ToolArg(description = DUE_DATE + "Omit when the user named no deadline; the server then sets the "
                    + "default deadline, the creation date plus 7 days.", required = false) String dueDate,
            @ToolArg(description = PRIORITY + "Omit for normal.", required = false) String priority,
            @ToolArg(description = BOARD + "Required. Pass the board the user names; otherwise the user's default "
                    + "board, which you keep in your own memory or instructions. Ask the user when you do not know it. "
                    + "The board of a card cannot be changed later.") String board) {
        return call(() -> cardService.create(new CreateCardRequest(text, openLaneToNull(assignee), blankToNull(dueDate), blankToNull(priority), board.trim())));
    }

    @Tool(name = "update_card", description = "Changes a card. Only the arguments given change; all of them are "
            + "applied together or not at all. A new assignee moves the open card into that lane, placed by due date; a "
            + "new priority moves it into the high, normal or parked cards of its lane. The board of a card cannot be "
            + "changed.")
    public ToolResponse updateCard(
            @ToolArg(description = ID) Long id,
            @ToolArg(description = "New full card text (replaces the old one; first line is the title). Read the "
                    + "card with get_card first to keep what is there. " + CHECKBOXES, required = false) String text,
            @ToolArg(description = ASSIGNEE + "Empty string or 'offen' moves the card to lane Offen.",
                    required = false) String assignee,
            @ToolArg(description = DUE_DATE + "An empty string resets it to the default deadline, today plus 7 "
                    + "days.", required = false) String dueDate,
            @ToolArg(description = PRIORITY, required = false) String priority) {
        return call(() -> {
            ObjectNode patch = mapper.createObjectNode();
            if (text != null) {
                patch.put("text", text);
            }
            if (assignee != null) {
                patch.put("assignee", openLaneToNull(assignee));
            }
            if (dueDate != null) {
                patch.put("dueDate", blankToNull(dueDate));
            }
            if (priority != null && !priority.isBlank()) {
                patch.put("priority", priority);
            }
            return cardService.patch(id, patch);
        });
    }

    @Tool(name = "finish_card", description = "Marks an open card done; it leaves the board. Use this when the "
            + "work is finished.")
    public ToolResponse finishCard(@ToolArg(description = ID) Long id) {
        return call(() -> cardService.done(id));
    }

    @Tool(name = "reopen_card", description = "Puts a done card back on the board, into its last lane (or Offen "
            + "if that lane is gone).")
    public ToolResponse reopenCard(@ToolArg(description = ID) Long id) {
        return call(() -> cardService.reopen(id));
    }

    @Tool(name = "delete_card", description = "Deletes a card for good. Only for cards created by mistake; to "
            + "finish work use finish_card.")
    public ToolResponse deleteCard(@ToolArg(description = ID) Long id) {
        return call(() -> {
            cardService.delete(id);
            return Map.of("deleted", id);
        });
    }

    @Tool(name = "add_person", description = "Adds a person with an own lane and returns the lane with its "
            + "username (derived from the name, such as lena-gruber; use it as assignee). Only on a board without "
            + "sign-in; with Keycloak the people come from the realm and this returns an error. Call it only after "
            + "the user confirmed that the person is missing from list_lanes. The name of a removed person brings "
            + "that lane back.")
    public ToolResponse addPerson(
            @ToolArg(description = DISPLAY_NAME) String displayName,
            @ToolArg(description = "E-mail address of the person.", required = false) String email) {
        return call(() -> peopleService.add(new PersonRequest(displayName, blankToNull(email))));
    }

    @Tool(name = "rename_person", description = "Changes the name and/or e-mail address of a person; the username "
            + "and the cards stay. Only on a board without sign-in.")
    public ToolResponse renamePerson(
            @ToolArg(description = PERSON) String username,
            @ToolArg(description = DISPLAY_NAME + " Omit to keep the name.", required = false) String displayName,
            @ToolArg(description = "New e-mail address; omit to keep it.", required = false) String email) {
        return call(() -> peopleService.rename(username == null ? null : username.trim(),
                new PersonRequest(blankToNull(displayName), blankToNull(email))));
    }

    @Tool(name = "remove_person", description = "Removes a person: the lane keeps its open cards but takes no new "
            + "ones and disappears once it is empty. Only on a board without sign-in. Ask the user before you call "
            + "it.")
    public ToolResponse removePerson(@ToolArg(description = PERSON) String username) {
        return call(() -> {
            peopleService.remove(username == null ? null : username.trim());
            return Map.of("removed", username);
        });
    }

    @Tool(name = "set_board_access", description = "Protects a board with a role, so that only people who hold the "
            + "role see it and its cards, or makes it public again. The role is a client role of cms-kanban that an "
            + "administrator created in Keycloak and gave to people or groups there; the user's roles are not "
            + "listed by any tool, so take the role name the user says. A board is protected, with or without "
            + "cards, only with a role the user holds; cards of people without the role stay assigned to them but "
            + "become invisible to them until a holder reassigns them. The role of a protected board can be "
            + "changed or removed only by a holder of it. Returns board, role and members (the people who hold the "
            + "role; cards of the board can be assigned only to them).")
    public ToolResponse setBoardAccess(
            @ToolArg(description = BOARD) String board,
            @ToolArg(description = "Name of the role, such as accounting; an empty string makes the board public.")
            String role) {
        return call(() -> boardAccess.set(board == null ? null : board.trim(), blankToNull(role == null ? null
                : role.trim())));
    }

    @Tool(name = "list_seasons", description = "Lists the festive looks (seasons) of the board: current is today's "
            + "season (null when none), seasons lists every season in priority order with id, German label, "
            + "nextWindow (from and to as YYYY-MM-DD: the calendar window containing today, else the next one) and "
            + "extraDates, the extra days on which the season is shown whatever the calendar says. Call it before "
            + "set_season_extra_dates.")
    public ToolResponse listSeasons() {
        return call(seasonService::list);
    }

    @Tool(name = "set_season_extra_dates", description = "Sets the extra dates of one season, for example the "
            + "Christmas look today for the Christmas party (fahr heute die Weihnachtsdeko). The call replaces the "
            + "whole list: read the season's current extraDates with list_seasons first and send them along with the "
            + "new ones; an empty list removes all. A date belongs to at most one season; a date that is an extra date "
            + "of another season is an error naming that season, and nothing changes. The wall screen switches by "
            + "itself when today's season changes. Needs the admin role: for anyone else the call is an error and "
            + "nothing changes; then tell the user to ask an administrator of the board.")
    public ToolResponse setSeasonExtraDates(
            @ToolArg(description = "Season id from list_seasons, such as christmas, new-year or easter.") String season,
            @ToolArg(description = "Every extra date the season shall have afterwards, as YYYY-MM-DD, computed from "
                    + "today of list_lanes.") List<String> dates) {
        if (!currentUser.isAdmin()) {
            return ToolResponse.error(NOT_ADMIN_SEASONS);
        }
        return call(() -> seasonService.setExtraDates(season == null ? null : season.trim(), dates));
    }

    @Tool(name = "get_my_board", description = "Reads the caller's personal board: the caller's own lanes (such as "
            + "Eingang, In Arbeit, Wartet; the first is the inbox), each with the open cards assigned to the caller, "
            + "from every board, in the caller's order. Use it when the user speaks of 'my lanes' or names one of "
            + "their personal lanes. The personal board never changes the team board.")
    public ToolResponse getMyBoard(
            @ToolArg(description = BOARD + "Omit for the cards of all boards.", required = false) String board) {
        return personal(() -> personalBoard.snapshot(currentUser.username(), null, blankToNull(board)));
    }

    @Tool(name = "place_my_card", description = "Moves one of the caller's open cards to one of the caller's "
            + "personal lanes, for example 'schieb die Lidl-Karte auf Wartet'. Only the caller's personal board "
            + "changes; the card keeps its team lane, position, board and every field.")
    public ToolResponse placeMyCard(@ToolArg(description = ID) long id,
            @ToolArg(description = "Name of one of the caller's personal lanes from get_my_board, any case.") String lane,
            @ToolArg(description = "0-based position in the lane; omit for the end.", required = false) Integer position) {
        return personal(() -> personalBoard.placeByName(currentUser.username(), null, null, id, lane, position));
    }

    /** {@link #call} for the personal board tools, with a clear error for a caller without a person. */
    private ToolResponse personal(Supplier<Object> action) {
        if (currentUser.username() == null) {
            return ToolResponse.error("The personal board needs a signed-in person; this connection has none "
                    + "(board without sign-in).");
        }
        return call(action);
    }

    /** {@code ""} and {@code offen} (any case) mean lane Offen, which the services spell {@code null}. */
    static String openLaneToNull(String assignee) {
        return assignee == null || assignee.isBlank() || CardService.OPEN_LANE_QUERY.equalsIgnoreCase(assignee.trim())
                ? null
                : assignee;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * Runs a service call and answers with its result as JSON. The errors the REST API answers with 4xx become tool
     * errors; the service's transaction has rolled back by then, so nothing changed.
     */
    private ToolResponse call(Supplier<Object> action) {
        try {
            return ToolResponse.success(mapper.writeValueAsString(action.get()));
        } catch (ApiException e) {
            return error(e.getMessage(), e.fields());
        } catch (ConstraintViolationException e) {
            Map<String, String> fields = new LinkedHashMap<>();
            for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
                fields.putIfAbsent(fieldName(violation.getPropertyPath()), violation.getMessage());
            }
            return error("The request is invalid.", fields);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not write the tool result as JSON", e);
        }
    }

    private static ToolResponse error(String message, Map<String, String> fields) {
        StringBuilder text = new StringBuilder(message);
        if (fields != null) {
            fields.forEach((field, fieldMessage) -> text.append('\n').append(field).append(": ").append(fieldMessage));
        }
        return ToolResponse.error(text.toString());
    }

    private static String fieldName(Path path) {
        String name = null;
        for (Path.Node node : path) {
            name = node.getName();
        }
        return name == null ? "arguments" : name;
    }
}
