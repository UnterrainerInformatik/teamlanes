package at.elitezettl.kanban.access;

import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * The access mode of this installation, for the rest of the code. Logs a warning at start-up in open mode.
 */
@ApplicationScoped
public class Access {

    private static final Logger LOG = Logger.getLogger(Access.class);

    static final String OPEN_MODE_WARNING = "KANBAN_AUTH_MODE=open: every request is accepted without sign-in and "
            + "may read and change every board. Run this installation in a trusted network only.";

    @Inject
    AuthConfig config;

    public AccessMode mode() {
        return config.mode();
    }

    public boolean isOpen() {
        return mode() == AccessMode.OPEN;
    }

    void onStart(@Observes StartupEvent event) {
        if (isOpen()) {
            LOG.warn(OPEN_MODE_WARNING);
        } else {
            LOG.info("KANBAN_AUTH_MODE=keycloak: /api and /mcp need an access token of the realm.");
        }
    }
}
