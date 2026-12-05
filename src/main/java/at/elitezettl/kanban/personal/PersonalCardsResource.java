package at.elitezettl.kanban.personal;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.identity.CurrentUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

@Path("/api/me/cards")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Personal board")
public class PersonalCardsResource {

    @Inject
    PersonalBoardService personal;

    @Inject
    CurrentUser user;

    @POST
    @Path("{id}/place")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Place a card on the personal board", description = "Body {\"laneId\": ..., \"position\": "
            + "...}: moves the card to that personal lane at the 0-based position (absent or past the end means the "
            + "end). The card's team lane, position, board, updatedAt and read marks stay. Answers with the personal "
            + "board. A lane id that is not one of the caller's is 404; a card that is not an open card assigned to "
            + "the caller is 409." + PersonalBoardResource.NO_PERSON)
    public PersonalBoardDto place(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = PersonalLanesResource.BOARD) @QueryParam("board") String board,
            @PathParam("id") long id, JsonNode body) {
        return personal.place(user.username(), language, board, id, body);
    }
}
