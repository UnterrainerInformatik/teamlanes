package at.elitezettl.kanban.lane;

import java.util.List;

/**
 * The light-theme accents of the lane colours, a copy of {@code lightAccents} in the web client's
 * {@code theme/LaneColors.kt} ({@code LanePaletteTest} compares the two). The server only needs them to measure how
 * far two lane colours are apart when it picks a colour for a new lane.
 */
public final class LanePalette {

    /** sRGB of {@code colorIndex} 0 to {@link LaneSync#COLOR_COUNT} - 1. */
    public static final List<Integer> LIGHT_ACCENTS = List.of(
            0x1E65AA, 0x337266, 0x2F761F, 0x73389B, 0xB0306F, 0x1D2999,
            0x7B41E1, 0x704F3F, 0xB403A2, 0x39515F, 0x2D2E30, 0x7F5E7A);

    private static final double[][] OKLAB = LIGHT_ACCENTS.stream().map(LanePalette::oklab).toArray(double[][]::new);

    private LanePalette() {
    }

    /** Perceptual distance (Euclidean in OKLab) between the accents of two colour indices. */
    public static double distance(int a, int b) {
        double[] x = OKLAB[a];
        double[] y = OKLAB[b];
        return Math.sqrt(square(x[0] - y[0]) + square(x[1] - y[1]) + square(x[2] - y[2]));
    }

    /** OKLab of an sRGB colour {@code 0xRRGGBB}, after Björn Ottosson's reference conversion. */
    static double[] oklab(int rgb) {
        double r = linear((rgb >> 16) & 0xFF);
        double g = linear((rgb >> 8) & 0xFF);
        double b = linear(rgb & 0xFF);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new double[] {
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        };
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double square(double x) {
        return x * x;
    }
}
