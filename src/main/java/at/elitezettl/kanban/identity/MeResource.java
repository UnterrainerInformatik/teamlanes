package at.elitezettl.kanban.identity;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/me")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Identity")
public class MeResource {

    @Inject
    CurrentUser user;

    @GET
    @Operation(summary = "Who am I", description = "Keycloak mode: the caller's identity from the access token: user "
            + "name (an e-mail address in realm elite), display name, e-mail and realm roles. Fields the token does "
            + "not carry are null. Signed in with a secondary account of a person, user name, display name and "
            + "e-mail are those of the person's main account. admin is true when the token lists the client role "
            + "admin of cms-kanban (resource_access.cms-kanban.roles; realm roles do not count): only administrators "
            + "may set season extra dates and send a test mail, everyone else gets 403. boardRoles lists the caller's client "
            + "roles of cms-kanban, sorted: the roles that can protect a board (see PUT /api/boards/{name}/access). "
            + "Open mode: the active person "
            + "named by the header X-Kanban-Person with empty roles and boardRoles, or every field null (empty roles) "
            + "for an anonymous caller; admin is always true.")
    public MeDto me() {
        return new MeDto(user.username(), user.name(), user.email(), user.roles(), user.isAdmin(), user.clientRoles());
    }
}
