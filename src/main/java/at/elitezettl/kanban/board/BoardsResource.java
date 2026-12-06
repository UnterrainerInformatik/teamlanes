package at.elitezettl.kanban.board;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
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

    @Inject
    BoardAccess access;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "List boards", description = "Every stored board the caller may see, also boards without "
            + "open cards, with name, openCardCount, myOpenCardCount (the open cards of the board assigned to the "
            + "caller, a secondary account counting as its main account; 0 for a caller without a person), deletable "
            + "(no open cards and not the default board (KANBAN_DEFAULT_BOARD, cms by default)) and role (the client role that protects the board, null "
            + "for a public board; a protected board is listed only to holders of its role), ordered by name. A board is stored when its first card is created or "
            + "with PUT /api/boards/{name}, and stays until it is deleted; reading a board does not store it.")
    public List<BoardSummaryDto> boards() {
        return board.boards(caller());
    }

    @PUT
    @Path("/{name}")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create a board", description = "Stores the board, for clients that want a board before its "
            + "first card. 201 with the board's summary when it was created, 200 with its summary when it existed "
            + "already (nothing changes); 400 naming board for an invalid name, 404 for a protected board the "
            + "caller does not hold the role of.")
    public Response create(@PathParam("name") String name) {
        BoardService.Created created = board.create(caller(), name);
        return Response.status(created.created() ? Response.Status.CREATED : Response.Status.OK)
                .entity(created.board()).build();
    }

    @DELETE
    @Path("/{name}")
    @Operation(summary = "Delete an empty board", description = "Removes a board without open cards: 204. Its done "
            + "cards stay unchanged and keep their board name; a new card on that name stores the board again. 409 "
            + "naming board while the board has open cards and for the default board (KANBAN_DEFAULT_BOARD, cms by default), 404 for a board that is "
            + "not stored or protected by a role the caller does not hold, 400 naming board for an invalid name. "
            + "The role of a protected board stays stored, so its done cards stay protected and the board is "
            + "protected again when it is stored again.")
    public void delete(@PathParam("name") String name) {
        board.delete(name);
    }

    @GET
    @Path("/{name}/access")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Board access", description = "Who may see the board: board, role (the client role of "
            + "cms-kanban that protects it, null for a public board) and members (user names of the people who hold "
            + "the role, read from Keycloak: users of the role and members of groups that have it, subgroups "
            + "included; empty for a public board). Works for any valid name, stored or not. A protected board "
            + "answers only holders of its role and 404 to everybody else; 400 naming board for an invalid name.")
    public BoardAccessDto access(@PathParam("name") String name) {
        return access.get(name);
    }

    @PUT
    @Path("/{name}/access")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Protect a board", description = "Sets the role that protects the board, or makes it public "
            + "again with role null, and answers like GET /api/boards/{name}/access. The role is a client role of "
            + "cms-kanban created in Keycloak by an administrator (1 to 64 characters of a-z, 0-9, '-', '_', '.'). "
            + "A public board can be protected only while it has no cards at all, open or done (409 naming board "
            + "otherwise), and only with a role the caller holds (400 naming role otherwise); a board that is not "
            + "stored yet is stored. The role of a protected board can be changed or removed only by a holder of "
            + "it (404 for everybody else), and a new role must be held by the caller too. A protected board is "
            + "invisible to callers without its role everywhere (404, left out of lists and counts), and its cards "
            + "can be assigned only to holders of the role. 409 in open mode, where nobody holds a role.")
    @RequestBody(description = "{\"role\": \"accounting\"} or {\"role\": null}")
    public BoardAccessDto setAccess(@PathParam("name") String name, JsonNode body) {
        if (body == null || !body.isObject() || !body.has(BoardRole.FIELD)
                || !(body.get(BoardRole.FIELD).isNull() || body.get(BoardRole.FIELD).isTextual())) {
            throw ApiException.badRequest(BoardRole.FIELD, "role is required: the name of a client role you hold, "
                    + "or null to make the board public.");
        }
        JsonNode role = body.get(BoardRole.FIELD);
        return access.set(name, role.isNull() ? null : role.asText());
    }

    private String caller() {
        return user.isAnonymous() ? null : user.username();
    }
}
