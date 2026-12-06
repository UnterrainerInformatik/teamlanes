package at.elitezettl.kanban.access;

import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.board.DefaultBoard;
import at.elitezettl.kanban.language.DefaultLanguage;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/access")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Access")
public class AccessResource {

    @Inject
    Access access;

    @Inject
    DefaultLanguage defaultLanguage;

    @Inject
    DefaultBoard defaultBoard;

    @ConfigProperty(name = "quarkus.oidc.auth-server-url")
    Optional<String> authServerUrl;

    @ConfigProperty(name = "quarkus.oidc.token.issuer")
    Optional<String> issuer;

    @ConfigProperty(name = "quarkus.oidc.client-id")
    String clientId;

    @GET
    @Operation(summary = "Access mode", description = "Needs no token in either mode. mode is keycloak or open. In "
            + "keycloak mode oidcUrl is the realm's issuer URL and clientId the public client to sign in with "
            + "(authorization code with PKCE); every other endpoint then needs that client's access token. In open "
            + "mode both are null and no endpoint needs a token: everybody who can reach the server may read and "
            + "change every board, so an open installation belongs in a trusted network only. A request may then "
            + "name the person it acts for in the header X-Kanban-Person (a username from GET /api/lanes). "
            + "defaultLanguage is the installation's default language (en, de, fr, it, es or uk, set by "
            + "KANBAN_DEFAULT_LANGUAGE, de by default): a client shows it when the user's browser names none of "
            + "these languages. defaultBoard is the installation's default board (set by KANBAN_DEFAULT_BOARD, cms by "
            + "default): always stored, never deletable, the board of a card created without board, and the board "
            + "a client opens for the old kiosk address /?kiosk=1.")
    public AccessDto access() {
        String language = defaultLanguage.get().tag();
        String board = defaultBoard.name();
        if (access.isOpen()) {
            return new AccessDto(AccessMode.OPEN.value(), null, null, language, board);
        }
        return new AccessDto(AccessMode.KEYCLOAK.value(), authServerUrl.or(() -> issuer).orElse(null), clientId,
                language, board);
    }
}
