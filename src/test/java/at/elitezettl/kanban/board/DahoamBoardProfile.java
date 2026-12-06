package at.elitezettl.kanban.board;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/** An installation whose default board is {@code dahoam} instead of {@code cms}. */
public class DahoamBoardProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("kanban.default-board", "dahoam");
    }
}
