package at.elitezettl.kanban.access;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * {@code kanban.auth.mode} ({@code KANBAN_AUTH_MODE}): {@code keycloak} (default) or {@code open}. Any other value
 * stops the start with a message naming the allowed values.
 */
@ConfigMapping(prefix = "kanban.auth")
public interface AuthConfig {

    @WithDefault("keycloak")
    AccessMode mode();
}
