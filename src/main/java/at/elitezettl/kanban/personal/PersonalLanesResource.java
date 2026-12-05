package at.elitezettl.kanban.personal;

import java.net.URI;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/me/lanes")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Personal board")
public class PersonalLanesResource {

    /** Description of the optional board filter of the answer. */
    static final String BOARD = "Board name to limit the cards of the answer to; absent for all boards.";

    private static final String NAME_RULES = " A name is 1 to 40 characters after trimming (else 400 naming name) and "
            + "unique among the caller's lanes, ignoring case (else 409).";

    @Inject
    PersonalBoardService personal;

    @Inject
    CurrentUser user;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Add a personal lane", description = "Body {\"name\": ...}. Adds the lane at the end and "
            + "answers 201 with the personal board." + NAME_RULES + PersonalBoardResource.NO_PERSON)
    public Response add(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = BOARD) @QueryParam("board") String board, JsonNode body) {
        return Response.created(URI.create("/api/me/board"))
                .entity(personal.addLane(user.username(), language, board, body)).build();
    }

    @PATCH
    @Path("{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Rename or move a personal lane", description = "Body with name and/or position (0-based "
            + "target index, past the end means the end); the other lanes close up. Answers with the personal board. "
            + "A lane id that is not one of the caller's is 404." + NAME_RULES + PersonalBoardResource.NO_PERSON)
    public PersonalBoardDto patch(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = BOARD) @QueryParam("board") String board, @PathParam("id") long id,
            JsonNode body) {
        return personal.patchLane(user.username(), language, board, id, body);
    }

    @DELETE
    @Path("{id}")
    @Operation(summary = "Delete a personal lane", description = "Deletes the lane; its cards go, in their order, to "
            + "the end of the first remaining lane. Deleting the last lane is 409. Answers with the personal board. A "
            + "lane id that is not one of the caller's is 404." + PersonalBoardResource.NO_PERSON)
    public PersonalBoardDto delete(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = BOARD) @QueryParam("board") String board, @PathParam("id") long id) {
        return personal.deleteLane(user.username(), language, board, id);
    }
}
