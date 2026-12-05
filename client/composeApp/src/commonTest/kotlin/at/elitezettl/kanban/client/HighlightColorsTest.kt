package at.elitezettl.kanban.client

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.theme.BoardColors
import at.elitezettl.kanban.client.theme.DARK_CARD_SURFACE
import at.elitezettl.kanban.client.theme.HighlightPalette
import at.elitezettl.kanban.client.theme.LIGHT_CARD_SURFACE
import at.elitezettl.kanban.client.theme.darkBoardColors
import at.elitezettl.kanban.client.theme.darkHighlightPalette
import at.elitezettl.kanban.client.theme.darkScheme
import at.elitezettl.kanban.client.theme.lightBoardColors
import at.elitezettl.kanban.client.theme.lightHighlightPalette
import at.elitezettl.kanban.client.theme.lightScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HighlightColorsTest {

    @Test
    fun oneDistinctTintPerColour() {
        for (palette in listOf(lightHighlightPalette, darkHighlightPalette)) {
            assertEquals(HighlightColor.entries.size, palette.colors.size)
            assertEquals(palette.colors.size, palette.colors.toSet().size)
        }
    }

    @Test
    fun textIsReadableOnEveryTint() {
        val light = lightColorScheme()
        val dark = darkColorScheme()
        check(lightHighlightPalette, listOf(light.onSurface, light.onSurfaceVariant))
        check(darkHighlightPalette, listOf(dark.onSurface, dark.onSurfaceVariant))
    }

    @Test
    fun noTintLooksLikeTheOverdueBackground() {
        for ((palette, overdue) in listOf(
            lightHighlightPalette to lightBoardColors.overdueContainer,
            darkHighlightPalette to darkBoardColors.overdueContainer,
        )) {
            for (color in HighlightColor.entries) {
                assertTrue(distance(palette[color], overdue) > 0.15f, "$color is close to the overdue background")
            }
        }
    }

    /** The translucent code background is visible on every card background and keeps the card text readable. */
    @Test
    fun codeBackgroundOnEveryCardBackground() {
        for ((board, card, text) in listOf(
            Triple(lightBoardColors, LIGHT_CARD_SURFACE, lightScheme.onSurfaceVariant),
            Triple(darkBoardColors, DARK_CARD_SURFACE, darkScheme.onSurfaceVariant),
        )) {
            for (background in cardBackgrounds(board, card)) {
                val code = board.codeBackground.compositeOver(background)
                assertTrue(distance(code, background) > 0.04f, "code background invisible on $background")
                assertTrue(contrast(text, code) >= 4.5, "$text on code over $background: ${contrast(text, code)}")
            }
        }
    }

    private fun cardBackgrounds(board: BoardColors, card: Color) =
        listOf(card, board.overdueContainer, board.hatchBackground, board.highContainer)

    private fun check(palette: HighlightPalette, texts: List<Color>) {
        for (color in HighlightColor.entries) {
            for (text in texts) {
                assertTrue(contrast(text, palette[color]) >= 4.5, "$text on $color: ${contrast(text, palette[color])}")
            }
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
