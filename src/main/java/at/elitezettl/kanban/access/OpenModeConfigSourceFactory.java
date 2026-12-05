package at.elitezettl.kanban.access;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

import org.eclipse.microprofile.config.spi.ConfigSource;

import io.smallrye.config.ConfigSourceContext;
import io.smallrye.config.ConfigSourceFactory;
import io.smallrye.config.ConfigValue;
import io.smallrye.config.PropertiesConfigSource;

/**
 * Switches security off at runtime when {@code kanban.auth.mode} is {@code open}: the OIDC tenant is disabled (no
 * contact with Keycloak), {@code /api} and {@code /mcp} are permitted without a token, authentication is no longer
 * proactive (an {@code Authorization} header is ignored) and the resource metadata is off. The values sit between
 * {@code application.properties} and environment variables, so a single setting decides the mode. In Keycloak mode,
 * or with a value that is not a mode at all (the {@link AuthConfig} mapping then fails the start), nothing is added.
 */
public class OpenModeConfigSourceFactory implements ConfigSourceFactory {

    static final int ORDINAL = 275;

    static final Map<String, String> OPEN_MODE = Map.of(
            "quarkus.oidc.tenant-enabled", "false",
            "quarkus.http.auth.permission.api.policy", "permit",
            "quarkus.http.auth.proactive", "false",
            "quarkus.oidc.resource-metadata.enabled", "false");

    @Override
    public Iterable<ConfigSource> getConfigSources(ConfigSourceContext context) {
        ConfigValue mode = context.getValue("kanban.auth.mode");
        boolean open = mode != null && mode.getValue() != null
                && AccessMode.OPEN.value().equals(mode.getValue().strip().toLowerCase(Locale.ROOT));
        return open ? List.of(new PropertiesConfigSource(OPEN_MODE, "kanban open mode", ORDINAL)) : List.of();
    }

    @Override
    public OptionalInt getPriority() {
        return OptionalInt.of(ORDINAL);
    }
}
