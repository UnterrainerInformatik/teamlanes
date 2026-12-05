package at.elitezettl.kanban.support;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * The server in Keycloak mode without {@code KANBAN_SMTP_HOST}: e-mail notifications are off.
 */
public class NoMailProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kanban.mail.smtp-host", "");
    }
}
