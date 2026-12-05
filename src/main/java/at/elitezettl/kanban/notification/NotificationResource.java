package at.elitezettl.kanban.notification;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

@Path("/api/me/notifications")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Identity")
public class NotificationResource {

    private static final String LANGUAGE_NOTE = " The first language of Accept-Language that is one of en, de, fr, "
            + "it, es, uk becomes the language of the caller's notification mails.";

    @Inject
    NotificationService service;

    @GET
    @Operation(summary = "My e-mail notifications", description = "Whether the server sends the caller e-mails when "
            + "someone else assigns a card to them or changes one of their cards. available: the server has mail "
            + "configured (Keycloak mode only) and the caller has an e-mail address. enabled: the caller's switch, "
            + "on by default, shared by every account of the person." + LANGUAGE_NOTE)
    public NotificationSettingDto get(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String acceptLanguage) {
        return service.get(acceptLanguage);
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Switch my e-mail notifications", description = "Sets the caller's switch and answers like "
            + "GET. Switching off drops the notifications collected for the caller and not sent yet. 409 when the "
            + "feature is not available (no mail server, open mode, or no e-mail address); 400 without a boolean "
            + "enabled." + LANGUAGE_NOTE)
    public NotificationSettingDto put(
            @RequestBody(description = "{\"enabled\": true} or {\"enabled\": false}") JsonNode body,
            @HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String acceptLanguage) {
        return service.set(body, acceptLanguage);
    }
}
