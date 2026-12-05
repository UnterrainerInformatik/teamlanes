package at.elitezettl.kanban.card;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * A board time zone far east of Vienna, to show that the days until due follow {@code kanban.time-zone}.
 */
public class TimeZoneProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kanban.time-zone", "Pacific/Kiritimati");
    }
}
