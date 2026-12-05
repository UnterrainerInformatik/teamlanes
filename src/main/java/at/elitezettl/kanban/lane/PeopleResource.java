package at.elitezettl.kanban.lane;

import java.net.URI;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/people")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "People", description = "The people of an installation in open mode (KANBAN_AUTH_MODE=open). In "
        + "Keycloak mode the people come from the realm and every endpoint here answers 409.")
public class PeopleResource {

    @Inject
    PeopleService people;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Add a person", description = "Creates a person with a person lane and answers 201 with the "
            + "lane as GET /api/lanes lists it. The username is derived once from displayName (lower case, words "
            + "joined by '-', umlauts transliterated, a number suffix such as -2 when taken) and never changes; use "
            + "it as assignee. A name an active person has already (ignoring case) is 409; the name of a removed "
            + "person makes that lane active again. 409 in Keycloak mode.")
    public Response add(PersonRequest request) {
        LaneDto lane = people.add(request);
        return Response.created(URI.create("/api/people/" + lane.username())).entity(lane).build();
    }

    @PATCH
    @Path("{username}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Rename a person", description = "Changes displayName and/or email; the username and the "
            + "cards stay. 404 for an unknown username, 409 when another active person has the name or in Keycloak "
            + "mode.")
    public LaneDto rename(@PathParam("username") String username, PersonRequest request) {
        return people.rename(username, request);
    }

    @DELETE
    @Path("{username}")
    @Operation(summary = "Remove a person", description = "Makes the person's lane inactive, as a disabled user in "
            + "Keycloak mode: open cards stay in the lane, it takes no new cards, and it disappears once it is "
            + "empty. Answers 204, also when the person was removed already. 404 for an unknown username, 409 in "
            + "Keycloak mode.")
    public Response remove(@PathParam("username") String username) {
        people.remove(username);
        return Response.noContent().build();
    }
}
