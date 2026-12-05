package at.elitezettl.kanban.lane;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.identity.AdminGate;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/lanes")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Lanes", description = "Lane Offen plus one lane per person: per user of realm elite in Keycloak mode, "
        + "per person added through /api/people in open mode.")
public class LaneResource {

    @Inject
    LaneService lanes;

    @Inject
    LaneSync sync;

    @Inject
    AdminGate adminGate;

    @GET
    @Operation(summary = "List lanes", description = "Lane Offen, every active person lane (also those without "
            + "cards) and inactive lanes that still hold open cards, in board order. Use this list to map a spoken "
            + "name (first name, last name, nickname) to the exact username the card endpoints expect; the server "
            + "does no fuzzy matching. When unsure which person is meant, ask the user.")
    public List<LaneDto> list() {
        return lanes.list();
    }

    @POST
    @Path("sync")
    @Operation(summary = "Sync lanes now", description = "Reads the realm's users and the holders of the roles "
            + "that protect boards from Keycloak now instead of waiting for the 10-minute schedule and answers with "
            + "the lanes. Only administrators (client role admin of cms-kanban) may call it; anyone else gets 403. "
            + "503 if Keycloak cannot be reached; the lanes then stay as they were. 409 in open mode, where people "
            + "are managed with /api/people.")
    public List<LaneDto> sync() {
        adminGate.require();
        sync.sync();
        return lanes.list();
    }
}
