package at.elitezettl.kanban.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.MutableClock;
import at.elitezettl.kanban.support.OpenModeProfile;
import at.elitezettl.kanban.support.SseTestClient;
import at.elitezettl.kanban.support.SseTestClient.Message;
import at.elitezettl.kanban.support.TestData;
import at.elitezettl.kanban.support.Tokens;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

/**
 * In open mode a board stream is never closed for token reasons, not even when a token was sent along.
 */
@QuarkusTest
@TestProfile(OpenModeProfile.class)
class OpenModeStreamTest {

    @TestHTTPResource("/api/board/events")
    URI events;

    @Inject
    LiveUpdateBroadcaster broadcaster;

    @Inject
    MutableClock clock;

    @Inject
    TestData testData;

    @BeforeEach
    void reset() {
        testData.reset();
    }

    @Test
    void streamStaysOpenPastAnyExpiry() throws Exception {
        String shortLived = Tokens.of("georg.huber@cms-building.at", "Georg Huber",
                Duration.ofSeconds(3));
        try (SseTestClient anonymous = SseTestClient.open(events, null);
                SseTestClient withToken = SseTestClient.open(events, shortLived)) {
            assertThat(anonymous.nextSnapshot(Duration.ofSeconds(5))).isNotNull();
            assertThat(withToken.nextSnapshot(Duration.ofSeconds(5))).isNotNull();

            clock.advance(Duration.ofDays(3650));
            broadcaster.keepalive();
            List<Message> received = anonymous.collect(Duration.ofSeconds(1));

            assertThat(received).filteredOn(message -> message.comment() != null).isNotEmpty();
            assertThat(anonymous.awaitEnd(Duration.ofMillis(200))).isFalse();
            assertThat(withToken.awaitEnd(Duration.ofMillis(200))).isFalse();
            assertThat(broadcaster.streamCount()).isEqualTo(2);
        }
    }
}
