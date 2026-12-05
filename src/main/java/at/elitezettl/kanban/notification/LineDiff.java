package at.elitezettl.kanban.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares two texts line by line, for the change marks of a notification mail. Whole lines are compared: a changed
 * line is one removed and one added line. A removed and an added line next to each other that differ only in the
 * checkbox marker ({@code - [ ]} against {@code - [x]}) become one ticked or unticked line.
 * <p>
 * The longest common subsequence is computed after trimming the common beginning and end; when more than
 * {@value #MAX_LINES} lines remain on either side, the whole middle is shown as removed and added instead, which bounds
 * the table.
 */
final class LineDiff {

    /** Above this many differing lines on either side the middle is not compared line by line. */
    static final int MAX_LINES = 2000;

    /** How a line of the comparison is marked. */
    enum Kind {
        UNCHANGED, ADDED, REMOVED, TICKED, UNTICKED
    }

    /** One line of the comparison, in the order it is shown; ticked and unticked lines show their new text. */
    record Line(Kind kind, String text) {

        boolean changed() {
            return kind != Kind.UNCHANGED;
        }
    }

    /** A checkbox item: indentation and bullet, the box's content, and the rest of the line. */
    private static final Pattern CHECKBOX = Pattern.compile("^([ \\t]*[-*+] \\[)([ xX])(\\](?: .*)?)$");

    private LineDiff() {
    }

    /** The lines of a text, split at line breaks; {@code null} and the empty text have no lines. */
    static List<String> lines(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        return List.of(text.split("\r?\n", -1));
    }

    static List<Line> diff(String before, String after) {
        return diff(lines(before), lines(after));
    }

    static List<Line> diff(List<String> before, List<String> after) {
        int prefix = 0;
        while (prefix < before.size() && prefix < after.size() && before.get(prefix).equals(after.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < before.size() - prefix && suffix < after.size() - prefix
                && before.get(before.size() - 1 - suffix).equals(after.get(after.size() - 1 - suffix))) {
            suffix++;
        }
        List<Line> result = new ArrayList<>();
        before.subList(0, prefix).forEach(line -> result.add(new Line(Kind.UNCHANGED, line)));
        List<String> oldMiddle = before.subList(prefix, before.size() - suffix);
        List<String> newMiddle = after.subList(prefix, after.size() - suffix);
        if (oldMiddle.size() > MAX_LINES || newMiddle.size() > MAX_LINES) {
            oldMiddle.forEach(line -> result.add(new Line(Kind.REMOVED, line)));
            newMiddle.forEach(line -> result.add(new Line(Kind.ADDED, line)));
        } else {
            result.addAll(lcs(oldMiddle, newMiddle));
        }
        before.subList(before.size() - suffix, before.size())
                .forEach(line -> result.add(new Line(Kind.UNCHANGED, line)));
        return mergeCheckboxes(result);
    }

    /** Line comparison by the longest common subsequence; a removed line comes before the added line in its place. */
    private static List<Line> lcs(List<String> before, List<String> after) {
        int n = before.size();
        int m = after.size();
        int[][] length = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                length[i][j] = before.get(i).equals(after.get(j))
                        ? length[i + 1][j + 1] + 1
                        : Math.max(length[i + 1][j], length[i][j + 1]);
            }
        }
        List<Line> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (before.get(i).equals(after.get(j))) {
                result.add(new Line(Kind.UNCHANGED, before.get(i)));
                i++;
                j++;
            } else if (length[i + 1][j] >= length[i][j + 1]) {
                result.add(new Line(Kind.REMOVED, before.get(i++)));
            } else {
                result.add(new Line(Kind.ADDED, after.get(j++)));
            }
        }
        while (i < n) {
            result.add(new Line(Kind.REMOVED, before.get(i++)));
        }
        while (j < m) {
            result.add(new Line(Kind.ADDED, after.get(j++)));
        }
        return result;
    }

    /**
     * Within each run of changed lines, pairs a removed line with an added line that differs only in the checkbox
     * marker, and shows the pair once, as ticked or unticked, where the added line stood.
     */
    private static List<Line> mergeCheckboxes(List<Line> lines) {
        List<Line> result = new ArrayList<>();
        int start = 0;
        while (start < lines.size()) {
            if (!lines.get(start).changed()) {
                result.add(lines.get(start++));
                continue;
            }
            int end = start;
            while (end < lines.size() && lines.get(end).changed()) {
                end++;
            }
            result.addAll(mergeRun(new ArrayList<>(lines.subList(start, end))));
            start = end;
        }
        return result;
    }

    private static List<Line> mergeRun(List<Line> run) {
        for (int a = 0; a < run.size(); a++) {
            Line added = run.get(a);
            if (added.kind() != Kind.ADDED) {
                continue;
            }
            for (int r = 0; r < run.size(); r++) {
                Line removed = run.get(r);
                if (removed.kind() == Kind.REMOVED) {
                    Kind toggle = toggle(removed.text(), added.text());
                    if (toggle != null) {
                        run.set(a, new Line(toggle, added.text()));
                        run.remove(r);
                        if (r < a) {
                            a--;
                        }
                        break;
                    }
                }
            }
        }
        return run;
    }

    /** {@code TICKED} or {@code UNTICKED} when the two lines differ only in the checkbox marker, otherwise null. */
    private static Kind toggle(String before, String after) {
        Matcher old = CHECKBOX.matcher(before);
        Matcher now = CHECKBOX.matcher(after);
        if (!old.matches() || !now.matches() || !old.group(1).equals(now.group(1))
                || !old.group(3).equals(now.group(3))) {
            return null;
        }
        boolean wasTicked = !old.group(2).equals(" ");
        boolean isTicked = !now.group(2).equals(" ");
        if (wasTicked == isTicked) {
            return null;
        }
        return isTicked ? Kind.TICKED : Kind.UNTICKED;
    }
}
