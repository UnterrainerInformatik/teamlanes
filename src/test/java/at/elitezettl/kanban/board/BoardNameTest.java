package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import at.elitezettl.kanban.common.ApiException;

class BoardNameTest {

    @ParameterizedTest
    @ValueSource(strings = { "cms", "elite", "elektrik", "georg", "a", "7", "halle-2", "2026-projekt",
            "abcdefghijklmnopqrstuvwxyz012345" })
    void validNames(String name) {
        assertThat(BoardName.isValid(name)).isTrue();
        assertThat(BoardName.valid(name)).isEqualTo(name);
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "CMS", "Elektrik", "-cms", "cms_2", "cms.2", "api-test!", "halle 2", "über",
            "abcdefghijklmnopqrstuvwxyz0123456" })
    void invalidNames(String name) {
        assertThat(BoardName.isValid(name)).isFalse();
        assertThatThrownBy(() -> BoardName.valid(name)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(400);
            assertThat(e.fields()).containsKey("board");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "api", "mcp", "q", "ai", "help", "assets", "boards", "me" })
    void reservedNames(String name) {
        assertThat(BoardName.isValid(name)).isFalse();
    }

    @Test
    void noNameIsInvalid() {
        assertThat(BoardName.isValid(null)).isFalse();
        assertThatThrownBy(() -> BoardName.valid(null)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.status()).isEqualTo(400));
    }
}
