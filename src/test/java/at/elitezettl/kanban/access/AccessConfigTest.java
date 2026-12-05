package at.elitezettl.kanban.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

/**
 * {@code KANBAN_AUTH_MODE} is read as a typed mode; open mode switches security off through the config source factory.
 */
class AccessConfigTest {

    @Test
    void defaultIsKeycloak() {
        assertThat(config(Map.of()).getConfigMapping(AuthConfig.class).mode()).isEqualTo(AccessMode.KEYCLOAK);
    }

    @Test
    void openIsRead() {
        assertThat(config(Map.of("kanban.auth.mode", "open")).getConfigMapping(AuthConfig.class).mode())
                .isEqualTo(AccessMode.OPEN);
    }

    @Test
    void typoFailsNamingTheAllowedValues() {
        assertThatThrownBy(() -> config(Map.of("kanban.auth.mode", "opne")))
                .hasStackTraceContaining("opne")
                .hasStackTraceContaining("open")
                .hasStackTraceContaining("keycloak");
    }

    @Test
    void openModeSwitchesSecurityOff() {
        SmallRyeConfig config = config(Map.of("kanban.auth.mode", "open",
                "quarkus.http.auth.permission.api.policy", "authenticated",
                "quarkus.oidc.tenant-enabled", "true"));

        assertThat(config.getValue("quarkus.http.auth.permission.api.policy", String.class)).isEqualTo("permit");
        assertThat(config.getValue("quarkus.oidc.tenant-enabled", Boolean.class)).isFalse();
        assertThat(config.getValue("quarkus.oidc.resource-metadata.enabled", Boolean.class)).isFalse();
        assertThat(config.getValue("quarkus.http.auth.proactive", Boolean.class)).isFalse();
    }

    @Test
    void keycloakModeChangesNothing() {
        SmallRyeConfig config = config(Map.of("kanban.auth.mode", "keycloak",
                "quarkus.http.auth.permission.api.policy", "authenticated"));

        assertThat(config.getValue("quarkus.http.auth.permission.api.policy", String.class))
                .isEqualTo("authenticated");
        assertThat(config.getOptionalValue("quarkus.oidc.tenant-enabled", Boolean.class)).isEmpty();
    }

    private static SmallRyeConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder()
                .withSources(new PropertiesConfigSource(properties, "test", 250))
                .withSources(new OpenModeConfigSourceFactory())
                .withMapping(AuthConfig.class)
                .build();
    }
}
