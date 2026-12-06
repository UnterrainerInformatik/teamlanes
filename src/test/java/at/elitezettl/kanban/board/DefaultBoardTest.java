package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import at.elitezettl.kanban.common.ApiException;

class DefaultBoardTest {

    @Test
    void validName() {
        DefaultBoard board = new DefaultBoard("dahoam");

        assertThat(board.name()).isEqualTo("dahoam");
        assertThat(board.is("dahoam")).isTrue();
        assertThat(board.is("cms")).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "  " })
    void blankCountsAsCms(String value) {
        assertThat(new DefaultBoard(value).name()).isEqualTo("cms");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Dahoam", "api", "-x", "da hoam" })
    void invalidNameStopsTheStart(String value) {
        DefaultBoard board = new DefaultBoard(value);

        assertThatThrownBy(() -> board.onStart(null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KANBAN_DEFAULT_BOARD").hasMessageContaining("lowercase letters a-z");
    }

    @Test
    void orDefault() {
        DefaultBoard board = new DefaultBoard("dahoam");

        assertThat(board.orDefault(null)).isEqualTo("dahoam");
        assertThat(board.orDefault("elektrik")).isEqualTo("elektrik");
        assertThatThrownBy(() -> board.orDefault("CMS")).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(400);
            assertThat(e.fields()).containsKey("board");
        });
    }
}
