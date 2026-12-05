package at.elitezettl.kanban.support;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * The server in open mode ({@code KANBAN_AUTH_MODE=open}): no token, people kept in the app. The default language is
 * French here, so a test can tell the setting from the built-in default German.
 */
public class OpenModeProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kanban.auth.mode", "open", "kanban.default-language", "fr");
    }
}
