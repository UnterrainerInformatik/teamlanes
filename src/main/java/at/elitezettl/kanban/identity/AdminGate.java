package at.elitezettl.kanban.identity;

import at.elitezettl.kanban.common.ApiException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Lets only administrators through (see {@link CurrentUser#isAdmin()}); REST endpoints and MCP tools go through the
 * same check.
 */
@ApplicationScoped
public class AdminGate {

    /** Message of the {@code 403} for a caller without the role. */
    public static final String MESSAGE = "Only administrators may do this.";

    @Inject
    CurrentUser user;

    /** @throws ApiException 403 when the caller is not an administrator */
    public void require() {
        if (!user.isAdmin()) {
            throw ApiException.forbidden(MESSAGE);
        }
    }
}
