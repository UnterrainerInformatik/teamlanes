package at.elitezettl.kanban.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.SseTestClient;
import at.elitezettl.kanban.support.SseTestClient.Message;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

@QuarkusTest
@TestProfile(KeepaliveProfile.class)
class KeepaliveTest {

    @TestHTTPResource("/api/board/events")
    URI events;

    @Inject
    LiveUpdateBroadcaster broadcaster;

    @Test
    void idleStreamReceivesKeepaliveComments() throws Exception {
        try (SseTestClient stream = SseTestClient.open(events, Tokens.georg())) {
            assertThat(stream.nextSnapshot(Duration.ofSeconds(5))).isNotNull();

            List<Message> received = stream.collect(Duration.ofMillis(3500));

            assertThat(received).filteredOn(message -> message.comment() != null).hasSizeGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void streamClosesOnceTheTokenHasExpired() throws Exception {
        String shortLived = Tokens.of(FakeKeycloakUsers.GEORG, "Georg Huber", Duration.ofSeconds(3));
        try (SseTestClient stream = SseTestClient.open(events, shortLived)) {
            assertThat(stream.nextSnapshot(Duration.ofSeconds(5))).isNotNull();

            assertThat(stream.awaitEnd(Duration.ofSeconds(8))).isTrue();
        }
        assertThat(broadcaster.streamCount()).isZero();
    }
}
