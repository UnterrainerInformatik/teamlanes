package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.common.ApiException;

class BoardRoleTest {

    @Test
    void acceptsClientRoleNames() {
        assertThat(BoardRole.isValid("accounting")).isTrue();
        assertThat(BoardRole.isValid("cms")).isTrue();
        assertThat(BoardRole.isValid("team-a_1.x")).isTrue();
        assertThat(BoardRole.isValid("a".repeat(BoardRole.MAX_LENGTH))).isTrue();
    }

    @Test
    void refusesOtherNames() {
        assertThat(BoardRole.isValid(null)).isFalse();
        assertThat(BoardRole.isValid("")).isFalse();
        assertThat(BoardRole.isValid("Accounting")).isFalse();
        assertThat(BoardRole.isValid("buch haltung")).isFalse();
        assertThat(BoardRole.isValid("a".repeat(BoardRole.MAX_LENGTH + 1))).isFalse();
    }

    @Test
    void invalidRoleNamesTheField() {
        assertThatThrownBy(() -> BoardRole.valid("Nope!"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(400);
                    assertThat(e.fields()).containsKey("role");
                });
    }
}
