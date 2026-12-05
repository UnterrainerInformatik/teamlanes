package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;

@QuarkusTest
class BoardTest {

    @Inject
    TestData testData;

    @Inject
    MutableClock clock;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void everythingInOneRequest() {
        Api.createCard("Offene Karte", null);
        Api.createCard("Erste von Georg", FakeKeycloakUsers.GEORG);
        Api.createCard("Zweite von Georg", FakeKeycloakUsers.GEORG);
        long done = Api.createCard("Erledigt", FakeKeycloakUsers.GEORG);
        Api.asGeorg().post("/api/cards/" + done + "/done").then().statusCode(200);

        JsonPath board = Api.board();

        assertThat(board.getList("lanes.kind")).containsExactly("OPEN", "PERSON");
        assertThat(board.getString("lanes[0].displayName")).isEqualTo("Offen");
        assertThat(Api.titlesInLane(board, null)).containsExactly("Offene Karte");
        assertThat(Api.titlesInLane(board, FakeKeycloakUsers.GEORG))
                .containsExactly("Erste von Georg", "Zweite von Georg");
        assertThat(board.getInt("lanes[0].openCardCount")).isEqualTo(1);
        assertThat(board.getInt("lanes[1].openCardCount")).isEqualTo(2);
        assertThat(board.getString("lanes[1].displayName")).isEqualTo("Georg Huber");
        assertThat(board.getBoolean("lanes[1].active")).isTrue();
        assertThat(board.getInt("overdueCardCount")).isZero();
        assertThat(Instant.parse(board.getString("generatedAt"))).isCloseTo(Instant.now(),
                within(Duration.ofMinutes(1)));
    }

    @Test
    void overdueCardsAreCounted() {
        Api.createCard("Alt", null);
        Api.createCard("Auch alt", FakeKeycloakUsers.SINA);
        clock.advance(Duration.ofDays(8));
        Api.createCard("Neu", null);

        assertThat(Api.board().getInt("overdueCardCount")).isEqualTo(2);
    }
}
