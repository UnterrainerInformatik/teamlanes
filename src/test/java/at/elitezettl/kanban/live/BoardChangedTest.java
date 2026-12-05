package at.elitezettl.kanban.live;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.lane.KeycloakUser;
import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.BoardChangedRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class BoardChangedTest {

    @Inject
    TestData testData;

    @Inject
    BoardChangedRecorder recorder;

    @Inject
    FakeKeycloakUsers keycloak;

    @BeforeEach
    void reset() {
        testData.reset();
        recorder.clear();
    }

    @Test
    void everyCommittedCardWriteIsObserved() {
        long id = Api.createCard("Karte", null);
        Api.asGeorg().body("{\"text\": \"Karte neu\"}").patch("/api/cards/" + id).then().statusCode(200);
        Api.move(id, FakeKeycloakUsers.SINA, null);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        Api.asGeorg().post("/api/cards/" + id + "/reopen").then().statusCode(200);
        Api.asGeorg().delete("/api/cards/" + id).then().statusCode(204);

        assertThat(recorder.committed()).extracting(BoardChanged::reason).containsExactly("card created",
                "card edited", "card moved", "card done", "card reopened", "card deleted");
    }

    @Test
    void aRolledBackChangeIsNotObserved() {
        long id = Api.createCard("Karte", null);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        recorder.clear();

        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(409);
        Api.asGeorg().body("{\"text\": \"\"}").patch("/api/cards/" + id).then().statusCode(400);

        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void laneSyncFiresOnlyWhenSomethingChanged() {
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);
        assertThat(recorder.committed()).isEmpty();

        keycloak.put(new KeycloakUser("kc-sina", FakeKeycloakUsers.SINA, "Sina", "Neu", FakeKeycloakUsers.SINA,
                true));
        Api.asGeorg().post("/api/lanes/sync").then().statusCode(200);

        assertThat(recorder.committed()).extracting(BoardChanged::reason).containsExactly("lane sync");
    }
}
