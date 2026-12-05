package at.elitezettl.kanban.live;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Keepalive every second, so the keepalive and token-expiry tests run in seconds instead of minutes.
 */
public class KeepaliveProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kanban.sse.keepalive-interval", "1s");
    }
}
