package at.elitezettl.kanban.mcp;

import at.elitezettl.kanban.board.BoardName;
import io.quarkiverse.mcp.server.ToolCallException;
import io.quarkiverse.mcp.server.ToolInputGuardrail;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Answers a {@code create_card} call without {@code board} (or with a blank one) with a tool error that tells the LLM
 * what to do, instead of the MCP server's bare "missing argument". It runs before the arguments are checked, so the
 * schema can still mark {@code board} as required.
 */
@ApplicationScoped
public class BoardRequired implements ToolInputGuardrail {

    static final String MESSAGE = "The request is invalid.\n" + BoardName.FIELD + ": is required. Pass the user's "
            + "default board from your memory or instructions, or ask the user which board the card belongs to.";

    @Override
    public void apply(ToolInputContext context) {
        String board = context.getArguments().getString(BoardName.FIELD);
        if (board == null || board.isBlank()) {
            throw new ToolCallException(MESSAGE);
        }
    }
}
