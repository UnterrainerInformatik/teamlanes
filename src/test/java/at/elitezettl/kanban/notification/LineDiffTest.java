package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import at.elitezettl.kanban.notification.LineDiff.Kind;
import at.elitezettl.kanban.notification.LineDiff.Line;

class LineDiffTest {

    @Test
    void identicalTextsAreUnchanged() {
        assertThat(LineDiff.diff("A\nB", "A\nB")).containsExactly(unchanged("A"), unchanged("B"));
    }

    @Test
    void emptyTexts() {
        assertThat(LineDiff.diff("", "")).isEmpty();
        assertThat(LineDiff.diff(null, "A")).containsExactly(added("A"));
        assertThat(LineDiff.diff("A", "")).containsExactly(removed("A"));
    }

    @Test
    void lineAdded() {
        assertThat(LineDiff.diff("Lidl Kassa tauschen\nFiliale Wels",
                "Lidl Kassa tauschen\nSeriennummer: 4711\nFiliale Wels"))
                .containsExactly(unchanged("Lidl Kassa tauschen"), added("Seriennummer: 4711"),
                        unchanged("Filiale Wels"));
    }

    @Test
    void lineRemoved() {
        assertThat(LineDiff.diff("A\nB\nC", "A\nC")).containsExactly(unchanged("A"), removed("B"), unchanged("C"));
    }

    @Test
    void lineChangedIsRemovedThenAdded() {
        assertThat(LineDiff.diff("Kassa\nAnsprechpartner: Hr. Maier\nWels",
                "Kassa\nAnsprechpartner: Fr. Huber\nWels"))
                .containsExactly(unchanged("Kassa"), removed("Ansprechpartner: Hr. Maier"),
                        added("Ansprechpartner: Fr. Huber"), unchanged("Wels"));
    }

    @Test
    void checkboxTicked() {
        assertThat(LineDiff.diff("Kassa\n- [ ] Gerät bestellen\nWels", "Kassa\n- [x] Gerät bestellen\nWels"))
                .containsExactly(unchanged("Kassa"), new Line(Kind.TICKED, "- [x] Gerät bestellen"),
                        unchanged("Wels"));
    }

    @Test
    void checkboxUnticked() {
        assertThat(LineDiff.diff("  - [X] Toner", "  - [ ] Toner"))
                .containsExactly(new Line(Kind.UNTICKED, "  - [ ] Toner"));
    }

    @Test
    void checkboxTickedAndTextChangedIsNoToggle() {
        assertThat(LineDiff.diff("- [ ] Toner", "- [x] Toner schwarz"))
                .containsExactly(removed("- [ ] Toner"), added("- [x] Toner schwarz"));
    }

    @Test
    void severalCheckboxesTickedInOneRun() {
        assertThat(LineDiff.diff("- [ ] A\n- [ ] B\nC", "- [x] A\n- [x] B\nC")).containsExactly(
                new Line(Kind.TICKED, "- [x] A"), new Line(Kind.TICKED, "- [x] B"), unchanged("C"));
    }

    @Test
    void reorderedLines() {
        assertThat(LineDiff.diff("A\nB\nC", "C\nA\nB"))
                .containsExactly(added("C"), unchanged("A"), unchanged("B"), removed("C"));
    }

    @Test
    void windowsLineBreaks() {
        assertThat(LineDiff.diff("A\r\nB", "A\nB")).containsExactly(unchanged("A"), unchanged("B"));
    }

    @Test
    void hugeMiddleIsRemovedAndAddedAsAWhole() {
        List<String> before = new ArrayList<>(List.of("Title"));
        List<String> after = new ArrayList<>(List.of("Title"));
        for (int i = 0; i < LineDiff.MAX_LINES + 1; i++) {
            before.add("old " + i);
            after.add("new " + i);
        }
        before.add("end");
        after.add("end");

        List<Line> diff = LineDiff.diff(before, after);

        assertThat(diff).hasSize(2 * (LineDiff.MAX_LINES + 1) + 2);
        assertThat(diff.getFirst()).isEqualTo(unchanged("Title"));
        assertThat(diff.get(1)).isEqualTo(removed("old 0"));
        assertThat(diff.get(LineDiff.MAX_LINES + 2)).isEqualTo(added("new 0"));
        assertThat(diff.getLast()).isEqualTo(unchanged("end"));
    }

    private static Line unchanged(String text) {
        return new Line(Kind.UNCHANGED, text);
    }

    private static Line added(String text) {
        return new Line(Kind.ADDED, text);
    }

    private static Line removed(String text) {
        return new Line(Kind.REMOVED, text);
    }
}
