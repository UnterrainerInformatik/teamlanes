package at.elitezettl.kanban.board;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

@Path("/api/board")
@Tag(name = "Board", description = "The view of one board: who works on what.")
public class BoardResource {

    /** Value of the query parameter {@code kiosk} that asks for the wall screen's view. */
    public static final String KIOSK = "1";

    @Inject
    BoardService board;

    @Inject
    CurrentUser user;

    @Inject
    DefaultBoard defaultBoard;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Board snapshot", description = "The view of one board: lane Offen first, with only the "
            + "board's unassigned cards, then the caller's own lane (not with kiosk=1), then every other person lane "
            + "that holds open cards of the board (ordered by display name). Each person lane holds all its open cards "
            + "top to bottom: the board's own cards first, then the cards of other boards, each card with foreign "
            + "(true for another board). focus is true when the board has open cards; then openCardCount, "
            + "overdueCardCount (open cards with overdue true) and unreadCardCount (open cards with unread true for the caller) count only the board's "
            + "own cards, otherwise all cards of the view. Every card's unread is computed for the caller. Done cards "
            + "are not part of it; GET /api/lanes lists all lanes. Cards of protected boards the caller does not hold the "
            + "role of are left out everywhere, and with kiosk=1 cards of every other protected board too. An "
            + "invalid board name is 400 naming board; a protected board the caller may not see is 404. role is "
            + "the role that protects the board, null for a public board.")
    public BoardDto board(
            @Parameter(description = "Board name; absent means the default board (KANBAN_DEFAULT_BOARD, cms by default).") @QueryParam("board") String name,
            @Parameter(description = "1 for the wall screen's view, without the caller's own lane.") @QueryParam("kiosk") String kiosk) {
        return board.snapshot(user.username(), defaultBoard.orDefault(name), KIOSK.equals(kiosk));
    }
}
