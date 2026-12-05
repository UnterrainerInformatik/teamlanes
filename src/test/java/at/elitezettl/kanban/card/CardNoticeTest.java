package at.elitezettl.kanban.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.support.Api;
import at.elitezettl.kanban.support.CardNoticeRecorder;
import at.elitezettl.kanban.support.FakeKeycloakUsers;
import at.elitezettl.kanban.support.TestData;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/**
 * Which card writes fire a {@link CardNotice}, and with what.
 */
@QuarkusTest
class CardNoticeTest {

    private static final String GEORG = FakeKeycloakUsers.GEORG;
    private static final String SINA = FakeKeycloakUsers.SINA;

    @Inject
    TestData testData;

    @Inject
    CardNoticeRecorder recorder;

    @BeforeEach
    void reset() {
        testData.reset();
        recorder.clear();
    }

    @Test
    void createWithAssigneeAssigns() {
        long id = Api.createCard("Lidl Kassa tauschen\nFiliale Wels", SINA);

        CardNotice notice = single();
        assertThat(notice.cardId()).isEqualTo(id);
        assertThat(notice.board()).isEqualTo("cms");
        assertThat(notice.title()).isEqualTo("Lidl Kassa tauschen");
        assertThat(notice.actor()).isEqualTo(GEORG);
        assertThat(notice.actorName()).isEqualTo("Georg Huber");
        assertThat(notice.previousAssignee()).isNull();
        assertThat(notice.assignee()).isEqualTo(SINA);
        assertThat(notice.entries()).containsExactly(new CardNotice.Entry(SINA, NoticeKind.ASSIGNED, null));
    }

    @Test
    void createInOffenFiresNothing() {
        Api.createCard("Drucker Büro 3", null);

        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void patchGivesOneKindPerChangedField() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        recorder.clear();

        patch(id, Map.of("text", "Drucker Büro 4", "dueDate", "2099-01-05", "priority", "high"));

        assertThat(single().entries()).containsExactly(
                new CardNotice.Entry(SINA, NoticeKind.TEXT, null),
                new CardNotice.Entry(SINA, NoticeKind.DUE, null),
                new CardNotice.Entry(SINA, NoticeKind.PRIORITY, null));
    }

    @Test
    void patchWithTheStoredValuesFiresNothing() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        recorder.clear();

        patch(id, Map.of("text", "Drucker Büro 3", "priority", "normal"));

        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void patchWithAnotherAssigneeGivesTheCardAway() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        recorder.clear();

        patch(id, Map.of("text", "Drucker Büro 4", "assignee", FakeKeycloakUsers.ANNA));

        CardNotice notice = single();
        assertThat(notice.previousAssignee()).isEqualTo(SINA);
        assertThat(notice.assignee()).isEqualTo(FakeKeycloakUsers.ANNA);
        assertThat(notice.entries()).containsExactly(
                new CardNotice.Entry(SINA, NoticeKind.UNASSIGNED, "Anna Berger"),
                new CardNotice.Entry(FakeKeycloakUsers.ANNA, NoticeKind.ASSIGNED, null));
    }

    @Test
    void moveToAnotherLaneAndToOffen() {
        long id = Api.createCard("Drucker Büro 3", null);
        recorder.clear();

        Api.move(id, SINA, null);
        Api.move(id, null, null);

        List<CardNotice> notices = recorder.committed();
        assertThat(notices).hasSize(2);
        assertThat(notices.get(0).entries()).containsExactly(new CardNotice.Entry(SINA, NoticeKind.ASSIGNED, null));
        assertThat(notices.get(1).entries()).containsExactly(new CardNotice.Entry(SINA, NoticeKind.UNASSIGNED, null));
    }

    @Test
    void reorderWithinTheLaneFiresNothing() {
        Api.createCard("A", SINA);
        long b = Api.createCard("B", SINA);
        recorder.clear();

        Api.move(b, SINA, 0);

        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void doneReopenAndDelete() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        recorder.clear();

        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        Api.asGeorg().post("/api/cards/" + id + "/reopen").then().statusCode(200);
        Api.asGeorg().delete("/api/cards/" + id).then().statusCode(204);

        assertThat(recorder.committed()).extracting(CardNotice::kinds).containsExactly(
                Set.of(NoticeKind.DONE), Set.of(NoticeKind.REOPENED), Set.of(NoticeKind.DELETED));
        assertThat(recorder.committed()).allSatisfy(notice -> {
            assertThat(notice.assignee()).isEqualTo(SINA);
            assertThat(notice.title()).isEqualTo("Drucker Büro 3");
        });
    }

    @Test
    void deletingADoneCardFiresNothing() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        Api.asGeorg().post("/api/cards/" + id + "/done").then().statusCode(200);
        recorder.clear();

        Api.asGeorg().delete("/api/cards/" + id).then().statusCode(204);

        assertThat(recorder.committed()).isEmpty();
    }

    @Test
    void aRejectedWriteFiresNothing() {
        long id = Api.createCard("Drucker Büro 3", SINA);
        recorder.clear();

        Api.asGeorg().body(Map.of("text", "Neu", "assignee", "nobody@cms-building.at")).patch("/api/cards/" + id)
                .then().statusCode(400);

        assertThat(recorder.committed()).isEmpty();
    }

    private CardNotice single() {
        assertThat(recorder.committed()).hasSize(1);
        return recorder.committed().getFirst();
    }

    private static void patch(long id, Map<String, Object> body) {
        Api.asGeorg().body(new HashMap<>(body)).patch("/api/cards/" + id).then().statusCode(200);
    }
}
