package at.elitezettl.kanban.lane;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The server's copy of the light lane accents matches the web client's palette, and the OKLab conversion is right.
 */
class LanePaletteTest {

    private static final Path LANE_COLORS = Path.of(
            "client/composeApp/src/commonMain/kotlin/at/elitezettl/kanban/client/theme/LaneColors.kt");

    private static final Pattern LIGHT_ACCENTS = Pattern.compile("val lightAccents = listOf\\(([^)]*)\\)");

    private static final Pattern ARGB = Pattern.compile("0xFF([0-9A-Fa-f]{6})");

    @Test
    void lightAccentsMatchTheWebClient() throws IOException {
        Matcher list = LIGHT_ACCENTS.matcher(Files.readString(LANE_COLORS));
        assertThat(list.find()).as("lightAccents in %s", LANE_COLORS).isTrue();
        List<Integer> client = ARGB.matcher(list.group(1)).results()
                .map(match -> Integer.parseInt(match.group(1), 16))
                .toList();

        assertThat(LanePalette.LIGHT_ACCENTS).isEqualTo(client).hasSize(LaneSync.COLOR_COUNT);
    }

    @Test
    void oklabOfWhiteAndBlack() {
        assertThat(LanePalette.oklab(0xFFFFFF)).containsExactly(new double[] { 1, 0, 0 }, within(1e-4));
        assertThat(LanePalette.oklab(0x000000)).containsExactly(new double[] { 0, 0, 0 }, within(1e-4));
    }

    @Test
    void distanceIsSymmetricAndZeroForTheSameColour() {
        assertThat(LanePalette.distance(3, 3)).isZero();
        assertThat(LanePalette.distance(2, 9)).isEqualTo(LanePalette.distance(9, 2)).isPositive();
    }
}
