package at.elitezettl.kanban.personal;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.board.BoardName;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.live.LiveUpdateBroadcaster;
import io.vertx.core.http.HttpServerResponse;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.Sse;
import jakarta.ws.rs.sse.SseEventSink;

@Path("/api/me/board")
@Tag(name = "Personal board", description = "The caller's own lanes with the open cards assigned to them, across "
        + "all boards. Moving a card here never changes the team board.")
public class PersonalBoardResource {

    static final String NO_PERSON = " A caller without a person (anonymous in open mode) gets 409.";

    @Inject
    PersonalBoardService personal;

    @Inject
    LiveUpdateBroadcaster broadcaster;

    @Inject
    CurrentUser user;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Personal board", description = "The caller's personal lanes in order (the first is the "
            + "inbox), each with its cards in personal order. Every open card assigned to the caller, on any board, is "
            + "in exactly one lane; cards assigned since the last call are appended to the inbox, done cards and cards "
            + "assigned to someone else leave. The first call creates the lanes Inbox, In progress, Waiting, named in "
            + "the first supported language of Accept-Language (en, de, fr, it, es, uk; else the installation's default "
            + "language). boards lists every "
            + "board with open cards of the caller; with board only that board's cards are returned, the lanes stay "
            + "complete. Cards of protected boards the caller does not hold the role of are left out, also when "
            + "they are assigned to the caller. season is the id of today's season (as on GET /api/board) or null. An "
            + "invalid board name is 400 naming board." + NO_PERSON)
    public PersonalBoardDto board(@HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = "Board name to limit the cards to; absent for all boards.") @QueryParam("board") String board) {
        return personal.snapshot(user.username(), language, board);
    }

    @GET
    @Path("events")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @Operation(summary = "Live personal board stream", description = "Server-sent events like GET "
            + "/api/board/events: the first event 'snapshot' carries what GET /api/me/board returns with the same "
            + "board, another follows every committed change to any card or to the caller's personal board (coalesced "
            + "within 200 ms) and every change of today's season, and a comment line at least every 25 s. In Keycloak mode the stream closes when the "
            + "access token it was opened with expires." + NO_PERSON)
    public void events(@Context SseEventSink sink, @Context Sse sse, @Context HttpServerResponse response,
            @HeaderParam(HttpHeaders.ACCEPT_LANGUAGE) String language,
            @Parameter(description = "Board name to limit the cards to; absent for all boards.") @QueryParam("board") String board) {
        String filter = board == null ? null : BoardName.valid(board);
        // fails with 409 for a caller without a person and creates the lanes on a first visit, before streaming
        personal.snapshot(user.username(), language, filter);
        response.putHeader("Cache-Control", "no-cache");
        response.putHeader("X-Accel-Buffering", "no");
        broadcaster.registerPersonal(sink, sse, user.username(), user.clientRoles(), filter, user.tokenExpiresAt());
    }
}
