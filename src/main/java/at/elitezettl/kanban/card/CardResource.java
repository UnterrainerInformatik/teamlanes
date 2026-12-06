package at.elitezettl.kanban.card;

import java.net.URI;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.board.BoardDto;
import at.elitezettl.kanban.board.BoardService;
import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/cards")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Cards", description = "Work items: a text (first line is the title), an assignee (a person lane or "
        + "Offen), a due date (the card's one deadline) and a priority (normal, high or parked). The server sets "
        + "order, age, days until due, overdue (open, not parked, past the due date) and audit fields. Each lane "
        + "holds the high cards on top, then the normal ones, then the parked ones; a parked card has no due date "
        + "and is never overdue.")
public class CardResource {

    /** Page size of {@code GET /api/cards/done} without {@code limit}. */
    static final int DEFAULT_DONE_LIMIT = 50;

    @Inject
    CardService cards;

    @Inject
    BoardService board;

    @Inject
    CurrentUser user;

    @GET
    @Operation(summary = "List open cards", description = "Open cards in lane order (lane Offen first, then the "
            + "person lanes by display name, each top to bottom), of all boards unless board is given. Done cards are "
            + "never listed. Cards of protected boards the caller does not hold the role of are left out; asking for "
            + "such a board is 404 naming board. An invalid board name is 400 naming board.")
    public List<CardDto> list(
            @Parameter(description = "Exact user name of a lane, or 'offen' for unassigned cards; absent for all open "
                    + "cards.") @QueryParam("assignee") String assignee,
            @Parameter(description = "Board name; absent for the cards of all boards.") @QueryParam("board") String board) {
        return cards.list(assignee, board);
    }

    @GET
    @Path("done")
    @Operation(summary = "List done cards", description = "Done cards, the most recently finished first (ties: "
            + "higher id first), as {cards, total}; total counts every done card matching the filters regardless of "
            + "paging. Each card has the shape of GET /api/cards/{id}, with lastAssignee and lastAssigneeName. Open "
            + "cards are never listed, nor cards of protected boards the caller does not hold the role of. All filters are optional and combine with AND. 400 naming board, from, to, "
            + "limit or offset for an invalid value; from after to is 400 naming from.")
    public DoneCardsDto done(
            @Parameter(description = "Board name; absent for the done cards of all boards.") @QueryParam("board") String board,
            @Parameter(description = "Exact user name of the creator.") @QueryParam("createdBy") String createdBy,
            @Parameter(description = "Exact user name of the person whose lane the card was in when it was "
                    + "finished (a secondary account counts as its main account), or 'offen' for lane Offen.")
            @QueryParam("assignee") String assignee,
            @Parameter(description = "Full text: every word must occur in the card text, case-insensitive, as a "
                    + "plain substring (no wildcards). Blank is ignored.") @QueryParam("q") String q,
            @Parameter(description = "First day the card was finished on, YYYY-MM-DD in the board's time zone, "
                    + "included.") @QueryParam("from") String from,
            @Parameter(description = "Last day the card was finished on, YYYY-MM-DD in the board's time zone, "
                    + "included.") @QueryParam("to") String to,
            @Parameter(description = "Page size, 1 to 200, default 50.") @QueryParam("limit") String limit,
            @Parameter(description = "Done cards to skip, 0 or more, default 0.") @QueryParam("offset") String offset) {
        return cards.listDone(board, createdBy, assignee, q, from, to, limit, offset, DEFAULT_DONE_LIMIT);
    }

    @GET
    @Path("{id}")
    @Operation(summary = "Read one card", description = "Returns an open or done card; 404 if it does not exist or "
            + "belongs to a protected board the caller does not hold the role of (the same for every endpoint that "
            + "takes a card id).")
    public CardDto get(@PathParam("id") long id) {
        return cards.get(id);
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create a card", description = "Creates an open card in its lane, within the block of its "
            + "priority (high cards on top), placed by due date after the cards due the same day. assignee is an "
            + "exact user name from GET /api/lanes (active lanes only) or null for lane Offen; the server never "
            + "guesses names. Without dueDate the due date is the creation date plus 7 days. A parked card takes no "
            + "dueDate (400) and goes to the bottom of its lane by creation time. The removed staleAfterDays, with "
            + "any value, is 400 naming it. Answers 201 with the card "
            + "and a Location header. board (default: the default board (KANBAN_DEFAULT_BOARD, cms by default)) is the board the card belongs to for good; an invalid "
            + "name is 400 naming board, a protected board the caller does not hold the role of is 404 naming "
            + "board. A card of a protected board can only be assigned to a holder of its role, else 400 naming "
            + "assignee (also on edit and move).")
    public Response create(@Valid @NotNull CreateCardRequest request) {
        CardDto card = cards.create(request);
        return Response.created(URI.create("/api/cards/" + card.id())).entity(card).build();
    }

    @PATCH
    @Path("{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Edit a card", description = "Changes only the fields present: text, dueDate "
            + "(YYYY-MM-DD; null resets it to today plus 7 days), priority and assignee, with the same limits as on "
            + "create; all fields are applied together or not at all. The removed staleAfterDays, with any value, is "
            + "400 naming it. A changed priority moves the open card into the block of its new priority, placed by "
            + "due date (parked by creation time). Parking drops the due date; a resulting priority parked with a "
            + "non-null dueDate is 400. Unparking without dueDate sets today plus 7 days. A "
            + "different assignee (exact user name of an active lane, or null for Offen) moves the open card into "
            + "that lane, placed by due date within its block, like move without position; 409 for a done card. An "
            + "explicit position is what move is for.")
    @RequestBody(description = "Any of {\"text\": \"...\", "
            + "\"dueDate\": \"2026-11-20\" | null, \"priority\": \"normal\" | \"high\" | \"parked\", "
            + "\"assignee\": \"user@example.com\" | null}")
    public CardDto patch(@PathParam("id") long id, JsonNode body) {
        return cards.patch(id, body);
    }

    @DELETE
    @Path("{id}")
    @Operation(summary = "Delete a card", description = "Deletes a card for good (for cards created by mistake). "
            + "To finish work use done instead.")
    public Response delete(@PathParam("id") long id) {
        cards.delete(id);
        return Response.noContent().build();
    }

    @POST
    @Path("{id}/move")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Assign or reorder a card", description = "Moves an open card into the lane of assignee "
            + "(exact user name of an active lane, or null for Offen; the field is required) at position (zero-based, "
            + "optional; beyond the end means the end), kept within the block of its priority (a position outside it "
            + "means the nearest end of the block). Without position the card is placed by due date, then age. "
            + "position counts in the lane as the view of board shows it (optional, default the card's own board): "
            + "the cards of that board first, then the cards of other boards; the card stays within its group and "
            + "lands in the lane order directly before the card that follows it there, so other boards' views keep "
            + "their order. The card's own board never changes. Answers with the snapshot of board (not the kiosk "
            + "view).")
    @RequestBody(description = "{\"assignee\": \"user@example.com\" | null, \"position\": 0, \"board\": \"cms\"}")
    public BoardDto move(@PathParam("id") long id, JsonNode body) {
        String view = cards.move(id, body);
        return board.snapshot(user.username(), view, false);
    }

    @POST
    @Path("{id}/read")
    @Operation(summary = "Mark a card as read", description = "Records that the caller has read the card now, so "
            + "its unread is false for the caller until another user changes its content again (text, priority, due "
            + "date, or creating or reopening it; moving and finishing do not count). Works for open "
            + "and done cards, repeating it is harmless, and it changes no card field (updatedAt stays). Reading a "
            + "card with GET does not mark it. Answers 204; 404 if the card does not exist.")
    public Response read(@PathParam("id") long id) {
        cards.markRead(id);
        return Response.noContent().build();
    }

    @POST
    @Path("{id}/done")
    @Operation(summary = "Finish a card", description = "Marks an open card done and removes it from the board. "
            + "409 if it is already done.")
    public CardDto done(@PathParam("id") long id) {
        return cards.done(id);
    }

    @POST
    @Path("{id}/reopen")
    @Operation(summary = "Reopen a done card", description = "Puts a done card back into its last lane (or Offen if "
            + "that lane is inactive), placed by due date within its priority block. 409 if it is open.")
    public CardDto reopen(@PathParam("id") long id) {
        return cards.reopen(id);
    }
}
