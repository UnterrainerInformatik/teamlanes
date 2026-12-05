package at.elitezettl.kanban.season;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/seasons")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Seasons", description = "Festive looks of the board (Christmas, New Year, Easter, ...) with their "
        + "calendar windows and extra dates.")
public class SeasonResource {

    @Inject
    SeasonService seasons;

    @GET
    @Operation(summary = "List seasons", description = "current is today's season in the board's time zone (null "
            + "when none): the season today is an extra date of, else the first season in this list whose calendar "
            + "window contains today. seasons lists every season in priority order (valentine, carnival, easter, "
            + "halloween, christmas, new-year) with id, German label, nextWindow (from and to as YYYY-MM-DD, both "
            + "included: the window containing today, else the next one) and extraDates (ascending). The board view "
            + "carries the same current season as season.")
    public SeasonsDto list() {
        return seasons.list();
    }

    @PUT
    @Path("{id}/extra-dates")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Set a season's extra dates", description = "Replaces the whole list of extra dates of "
            + "the season with the given ISO dates (YYYY-MM-DD, duplicates removed) and answers with the season as "
            + "listed. To add a date, read the list with GET /api/seasons first and send the old dates along with the "
            + "new one; an empty array removes all. On an extra date the season is shown whatever the calendar says. "
            + "A date belongs to at most one season: a date that is an extra date of another season is 409 naming "
            + "that season, and nothing changes. Unknown id is 404; a value that is not an ISO date, or more than 100 "
            + "dates, is 400. Past dates may stay and have no effect. When today's season changes, open board streams "
            + "receive a new snapshot. Only administrators (client role admin of cms-kanban; everyone in open mode) "
            + "may do it; anyone else gets 403 and nothing changes.")
    public SeasonDto setExtraDates(
            @Parameter(description = "Season id, such as christmas or new-year.") @PathParam("id") String id,
            @RequestBody(description = "Array of ISO dates, such as [\"2026-12-04\"].") List<String> dates) {
        return seasons.setExtraDates(id, dates);
    }
}
