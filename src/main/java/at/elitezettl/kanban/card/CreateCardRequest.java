package at.elitezettl.kanban.card;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of {@code POST /api/cards}. Any other field in the body is ignored, except the removed stale threshold, which is
 * read only to answer it with 400.
 */
public record CreateCardRequest(
        @Schema(description = "Card text, 1 to 100000 characters after trimming. The first non-blank line is a short "
                + "title of at most 4000 characters; deadlines and details may follow and are extended by editing.", required = true)
        @NotBlank(message = "The text must not be empty.") String text,
        @Schema(description = "Exact user name (an e-mail address) of an active person lane from GET /api/lanes; "
                + "absent or null puts the card into lane Offen.", nullable = true)
        String assignee,
        @Schema(description = "Calendar day the work is due, YYYY-MM-DD (no time): the card's one deadline; it counts "
                + "as overdue from the day after. A date in the past is accepted. Absent or null: the creation date "
                + "plus 7 days, so every card has a due date. Send a deadline the user mentions here; the server "
                + "derives dueInDays and overdue from it. Not allowed for a parked card (400).", nullable = true,
                format = "date", example = "2026-11-20")
        String dueDate,
        @Schema(description = "normal, high or parked; absent or null means normal. High cards stand above all "
                + "normal cards of their lane. A parked card lies around without a deadline: no due date, never "
                + "overdue, at the bottom of its lane.", nullable = true, enumeration = { "normal", "high", "parked" })
        String priority,
        @Schema(description = "Board the card belongs to (1 to 32 characters of a-z, 0-9 and '-', starting with a "
                + "letter or digit; not api, mcp, q, ai, help, assets or boards); absent or null means "
                + "the default board (KANBAN_DEFAULT_BOARD, cms by default). It never changes afterwards.", nullable = true, example = "cms")
        String board,
        /*
         * The removed stale threshold: null when absent, a node (NullNode for JSON null) when sent, so any value is
         * answered with 400.
         */
        @Schema(hidden = true) @JsonProperty("staleAfterDays") JsonNode removedStaleAfterDays) {

    /** A request without the removed field, for callers other than JSON (the MCP tools). */
    public CreateCardRequest(String text, String assignee, String dueDate, String priority, String board) {
        this(text, assignee, dueDate, priority, board, null);
    }
}
