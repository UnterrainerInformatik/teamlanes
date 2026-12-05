package at.elitezettl.kanban.board;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/boards")
@Tag(name = "Board")
public class BoardsResource {

    @Inject
    BoardService board;

    @Inject
    CurrentUser user;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "List boards", description = "Every stored board, also boards without open cards, with name, "
            + "openCardCount, myOpenCardCount (the open cards of the board assigned to the caller, a secondary "
            + "account counting as its main account; 0 for a caller without a person) and deletable (no open cards "
            + "and not the default board cms), ordered by name. A board is stored when its first card is created or "
            + "with PUT /api/boards/{name}, and stays until it is deleted; reading a board does not store it.")
    public List<BoardSummaryDto> boards() {
        return board.boards(caller());
    }

    @PUT
    @Path("/{name}")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create a board", description = "Stores the board, for clients that want a board before its "
            + "first card. 201 with the board's summary when it was created, 200 with its summary when it existed "
            + "already (nothing changes); 400 naming board for an invalid name.")
    public Response create(@PathParam("name") String name) {
        BoardService.Created created = board.create(caller(), name);
        return Response.status(created.created() ? Response.Status.CREATED : Response.Status.OK)
                .entity(created.board()).build();
    }

    @DELETE
    @Path("/{name}")
    @Operation(summary = "Delete an empty board", description = "Removes a board without open cards: 204. Its done "
            + "cards stay unchanged and keep their board name; a new card on that name stores the board again. 409 "
            + "naming board while the board has open cards and for the default board cms, 404 for a board that is "
            + "not stored, 400 naming board for an invalid name.")
    public void delete(@PathParam("name") String name) {
        board.delete(name);
    }

    private String caller() {
        return user.isAnonymous() ? null : user.username();
    }
}
