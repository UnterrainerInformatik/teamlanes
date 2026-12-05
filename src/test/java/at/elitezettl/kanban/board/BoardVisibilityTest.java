package at.elitezettl.kanban.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class BoardVisibilityTest {

    private static final Map<String, String> PROTECTED = Map.of("accounting", "accounting", "hr", "hr");

    @Test
    void holderSeesTheBoard() {
        BoardVisibility visibility = new BoardVisibility(Set.of("accounting"), PROTECTED);

        assertThat(visibility.canSee("accounting")).isTrue();
        assertThat(visibility.canSee("cms")).isTrue();
        assertThat(visibility.canSee("hr")).isFalse();
        assertThat(visibility.hidden()).containsExactly("hr");
        assertThat(visibility.role("accounting")).isEqualTo("accounting");
        assertThat(visibility.role("cms")).isNull();
    }

    @Test
    void nonHolderSeesOnlyPublicBoards() {
        BoardVisibility visibility = new BoardVisibility(Set.of("admin"), PROTECTED);

        assertThat(visibility.canSee("cms")).isTrue();
        assertThat(visibility.canSee("accounting")).isFalse();
        assertThat(visibility.hidden()).containsExactlyInAnyOrder("accounting", "hr");
    }

    @Test
    void openModeWithoutRolesHidesEveryProtectedBoard() {
        BoardVisibility visibility = new BoardVisibility(Set.of(), PROTECTED);

        assertThat(visibility.hidden()).containsExactlyInAnyOrder("accounting", "hr");
        assertThat(visibility.canSee("elektrik")).isTrue();
    }

    @Test
    void wallScreenShowsOnlyItsOwnProtectedBoard() {
        BoardVisibility holder = new BoardVisibility(Set.of("accounting", "hr"), PROTECTED);

        assertThat(holder.forKiosk("cms").hidden()).containsExactlyInAnyOrder("accounting", "hr");
        assertThat(holder.forKiosk("accounting").hidden()).containsExactly("hr");
        assertThat(holder.forKiosk("accounting").canSee("cms")).isTrue();
    }
}
