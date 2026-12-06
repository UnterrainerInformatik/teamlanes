package at.elitezettl.kanban.board;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.live.LiveUpdateBroadcaster;
import io.vertx.core.http.HttpServerResponse;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.Sse;
import jakarta.ws.rs.sse.SseEventSink;

@Path("/api/board/events")
@Tag(name = "Board")
public class BoardEventsResource {

    @Inject
    LiveUpdateBroadcaster broadcaster;

    @Inject
    CurrentUser user;

    @Inject
    BoardAccess boardAccess;

    @Inject
    DefaultBoard defaultBoard;

    @GET
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @Operation(summary = "Live board stream", description = "Server-sent events. The first event 'snapshot' carries "
            + "exactly what GET /api/board returns for the caller with the same board and kiosk (lane Offen with "
            + "only the board's unassigned cards); another 'snapshot' "
            + "follows every committed change to a card of any board "
            + "(changes within 200 ms are coalesced), and after a read mark of the caller to the caller's streams "
            + "only. A comment line arrives at least every 25 s. In Keycloak mode the server closes the "
            + "stream when the access token it was opened with expires; reconnect with a fresh token. The token must "
            + "be sent as Authorization header; a token in the query string is not accepted. In open mode the "
            + "stream is never closed for token reasons; send X-Kanban-Person to get a person's view. Every snapshot applies the "
            + "board access of the roles the stream was opened with. An invalid board name is 400 naming board; a "
            + "protected board the caller may not see is 404.")
    public void events(@Context SseEventSink sink, @Context Sse sse, @Context HttpServerResponse response,
            @Parameter(description = "Board name; absent means the default board (KANBAN_DEFAULT_BOARD, cms by default).") @QueryParam("board") String name,
            @Parameter(description = "1 for the wall screen's view, without the caller's own lane.") @QueryParam("kiosk") String kiosk) {
        String board = defaultBoard.orDefault(name);
        boardAccess.checkVisible(boardAccess.caller(), board);
        response.putHeader("Cache-Control", "no-cache");
        response.putHeader("X-Accel-Buffering", "no");
        broadcaster.register(sink, sse, user.username(), user.clientRoles(), board, BoardResource.KIOSK.equals(kiosk),
                user.tokenExpiresAt());
    }
}
