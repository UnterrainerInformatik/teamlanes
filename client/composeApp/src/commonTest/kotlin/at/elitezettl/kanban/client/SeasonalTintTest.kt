package at.elitezettl.kanban.client

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import at.elitezettl.kanban.client.season.SEASONAL_LANE_ALPHA
import at.elitezettl.kanban.client.season.Season
import at.elitezettl.kanban.client.season.seasonalTint
import at.elitezettl.kanban.client.theme.DARK_CARD_SURFACE
import at.elitezettl.kanban.client.theme.LIGHT_CARD_SURFACE
import at.elitezettl.kanban.client.theme.darkLanePalette
import at.elitezettl.kanban.client.theme.darkScheme
import at.elitezettl.kanban.client.theme.lightLanePalette
import at.elitezettl.kanban.client.theme.lightScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SeasonalTintTest {

    @Test
    fun headerTextsKeepTheirContrastOnEveryTint() {
        for (season in Season.entries) {
            for (dark in listOf(false, true)) {
                val scheme = if (dark) darkScheme else lightScheme
                val tint = seasonalTint(season, dark)
                for ((name, background) in listOf("header" to tint.header, "board" to tint.background)) {
                    assertTrue(contrast(scheme.onSurface, background) >= 4.5, "$season dark=$dark text on $name")
                    assertTrue(contrast(scheme.primary, background) >= 4.5, "$season dark=$dark name button on $name")
                    assertTrue(contrast(scheme.onSurfaceVariant, background) >= 4.5, "$season dark=$dark hint on $name")
                }
            }
        }
    }

    @Test
    fun lanesAndCardsStillStandOutAndKeepTheirColours() {
        for (season in Season.entries) {
            for (dark in listOf(false, true)) {
                val tint = seasonalTint(season, dark)
                val card = if (dark) DARK_CARD_SURFACE else LIGHT_CARD_SURFACE
                val scheme = if (dark) darkScheme else lightScheme
                assertTrue(distance(card, tint.background) > 0.03f, "$season dark=$dark card on board")
                assertTrue(distance(scheme.surfaceContainer, tint.background) > 0.03f, "$season dark=$dark lane on board")
            }
        }
        // The tint is drawn on its own areas; the theme the lanes and cards are drawn with is untouched
        assertEquals(LIGHT_CARD_SURFACE, lightScheme.surfaceContainerHigh)
        assertEquals(DARK_CARD_SURFACE, darkScheme.surfaceContainerHigh)
        assertEquals(12, lightLanePalette.size)
        assertEquals(12, darkLanePalette.size)
    }

    @Test
    fun laneHeadingsKeepTheirContrastOnTranslucentLanes() {
        for (season in Season.entries) {
            for (dark in listOf(false, true)) {
                val tint = seasonalTint(season, dark)
                val scheme = if (dark) darkScheme else lightScheme
                val palette = if (dark) darkLanePalette else lightLanePalette
                palette.forEachIndexed { i, lane ->
                    val shown = lane.container.copy(alpha = SEASONAL_LANE_ALPHA).compositeOver(tint.background)
                    assertTrue(contrast(lane.accent, shown) >= 4.5, "$season dark=$dark lane $i heading")
                }
                val open = scheme.surfaceContainer.copy(alpha = SEASONAL_LANE_ALPHA).compositeOver(tint.background)
                assertTrue(contrast(scheme.onSurface, open) >= 4.5, "$season dark=$dark Offen heading")
                assertTrue(contrast(scheme.onSurfaceVariant, open) >= 4.5, "$season dark=$dark empty hint")
            }
        }
    }

    @Test
    fun tintFollowsTheTheme() {
        for (season in Season.entries) {
            assertTrue(seasonalTint(season, dark = false).header.luminance() > 0.5f, "$season light")
            assertTrue(seasonalTint(season, dark = true).header.luminance() < 0.1f, "$season dark")
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return max(la, lb).toDouble() / min(la, lb)
    }

    private fun distance(a: Color, b: Color): Float {
        val dr = a.red - b.red
        val dg = a.green - b.green
        val db = a.blue - b.blue
        return sqrt(dr * dr + dg * dg + db * db)
    }
}
