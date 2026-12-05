package at.elitezettl.kanban.lane;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Body of {@code POST /api/people} and {@code PATCH /api/people/{username}}.
 */
public record PersonRequest(
        @Schema(description = "Name shown on the board, 1 to 80 characters after trimming, unique (ignoring case) "
                + "among the active people. Required on POST; on PATCH absent or null keeps the name.",
                example = "Anna Berger", nullable = true)
        String displayName,
        @Schema(description = "E-mail address, shown nowhere but returned with the lane. Absent or null: none on "
                + "POST, unchanged on PATCH; an empty string removes it.", nullable = true)
        String email) {
}
