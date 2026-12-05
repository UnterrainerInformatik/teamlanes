package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import at.elitezettl.kanban.client.theme.DARK_CARD_SURFACE
import at.elitezettl.kanban.client.theme.LIGHT_CARD_SURFACE
import at.elitezettl.kanban.client.theme.LaneColor
import at.elitezettl.kanban.client.theme.darkBoardColors
import at.elitezettl.kanban.client.theme.darkLanePalette
import at.elitezettl.kanban.client.theme.darkScheme
import at.elitezettl.kanban.client.theme.forIndex
import at.elitezettl.kanban.client.theme.lightBoardColors
import at.elitezettl.kanban.client.theme.lightLanePalette
import at.elitezettl.kanban.client.theme.lightScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Smallest RGB distance between a high card's tint and the lane background or a normal card, so it stands out. */
private const val MIN_TINT_DISTANCE = 0.1f

/**
 * Smallest OKLab distance between two lane accents of one theme. The palette before 2026-11-26 had green and lime
 * green at 0.022 (light) and 0.052 (dark), which neighbouring lanes made hard to tell apart.
 */
private const val MIN_ACCENT_DISTANCE = 0.08f

class LaneColorsTest {

    @Test
    fun twelveDistinctColoursPerTheme() {
        for (palette in listOf(lightLanePalette, darkLanePalette)) {
            assertEquals(12, palette.size)
            assertEquals(12, palette.map { it.accent }.toSet().size)
            assertEquals(12, (0..11).mapNotNull { palette.forIndex(it) }.toSet().size)
        }
    }

    @Test
    fun accentsOfOneThemeAreClearlyApart() {
        for ((theme, palette) in listOf("light" to lightLanePalette, "dark" to darkLanePalette)) {
            for (i in palette.indices) {
                for (j in i + 1 until palette.size) {
                    val distance = oklabDistance(palette[i].accent, palette[j].accent)
                    assertTrue(distance > MIN_ACCENT_DISTANCE, "$theme accents $i and $j are only $distance apart")
                }
            }
        }
    }

    @Test
    fun noColourAndUnknownIndicesAreNeutral() {
        assertNull(lightLanePalette.forIndex(null))
        assertNull(lightLanePalette.forIndex(12))
        assertNull(darkLanePalette.forIndex(-1))
    }

    @Test
    fun accentsAreReadableOnCardsAndLaneBackgrounds() {
        check(lightLanePalette, LIGHT_CARD_SURFACE)
        check(darkLanePalette, DARK_CARD_SURFACE)
    }

    @Test
    fun noLaneColourLooksLikeTheOverdueOrange() {
        val overdue = listOf(Color(0xFFC25E00), Color(0xFFFFB870))
        for (lane in lightLanePalette + darkLanePalette) {
            for (orange in overdue) {
                assertTrue(distance(lane.accent, orange) > 0.25f, "${lane.accent} is close to $orange")
            }
        }
    }

    @Test
    fun highCardTintIsReadableAndStandsOutFromTheLane() {
        val themes = listOf(
            Triple(lightLanePalette, lightScheme, lightBoardColors.highContainer),
            Triple(darkLanePalette, darkScheme, darkBoardColors.highContainer),
        )
        for ((palette, scheme, openHigh) in themes) {
            val backgrounds = palette.mapIndexed { index, lane -> "lane $index" to (lane.highContainer to lane.container) } +
                ("Offen" to (openHigh to scheme.surfaceContainer))
            for ((name, pair) in backgrounds) {
                val (high, lane) = pair
                for (text in listOf(scheme.onSurface, scheme.onSurfaceVariant)) {
                    assertTrue(contrast(text, high) >= 4.5, "text on the high card in $name: ${contrast(text, high)}")
                }
                assertTrue(distance(high, lane) >= MIN_TINT_DISTANCE, "high card in $name looks like its lane")
                assertTrue(distance(high, scheme.surfaceContainerHigh) >= MIN_TINT_DISTANCE, "high card in $name looks normal")
            }
        }
    }

    private fun check(palette: List<LaneColor>, cardSurface: Color) {
        palette.forEachIndexed { index, lane ->
            assertTrue(contrast(lane.accent, cardSurface) >= 4.5, "accent $index on the card surface")
            assertTrue(contrast(lane.accent, lane.container) >= 4.5, "accent $index on its lane background")
            assertTrue(contrast(lane.onAccent, lane.accent) >= 4.5, "badge text $index")
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return max(la, lb).toDouble() / min(la, lb)
    }

    private fun oklabDistance(a: Color, b: Color): Float {
        val x = a.convert(ColorSpaces.Oklab)
        val y = b.convert(ColorSpaces.Oklab)
        val dl = x.red - y.red
        val da = x.green - y.green
        val db = x.blue - y.blue
        return sqrt(dl * dl + da * da + db * db)
    }

    private fun distance(a: Color, b: Color): Float {
        val dr = a.red - b.red
        val dg = a.green - b.green
        val db = a.blue - b.blue
        return sqrt(dr * dr + dg * dg + db * db)
    }
}
