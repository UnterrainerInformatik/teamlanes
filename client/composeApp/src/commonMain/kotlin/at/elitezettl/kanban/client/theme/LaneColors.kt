package at.elitezettl.kanban.client.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The colour of a person lane: [accent] for heading, count badge and card frame, [onAccent] for the text on the
 * badge, [container] for the lane background, [highContainer] for the background of a high card that is not overdue:
 * the card surface tinted in the accent, clearly stronger than [container].
 */
@Immutable
data class LaneColor(val accent: Color, val onAccent: Color, val container: Color, val highContainer: Color)

/** Card surface (`surfaceContainerHigh`) in light and dark mode; the accents are checked against it. */
internal val LIGHT_CARD_SURFACE = Color(0xFFFFFFFF)
internal val DARK_CARD_SURFACE = Color(0xFF2A2D34)

/** Neutral lane background (`surfaceContainer`); the dark lane containers are tinted from it, the light ones from
 * white, so the accent keeps its contrast on them. */
internal val LIGHT_LANE_SURFACE = Color(0xFFE6E8EF)
internal val DARK_LANE_SURFACE = Color(0xFF1D2026)

/**
 * Accents for `colorIndex` 0 to 11: blue, teal, green, purple, pink, indigo, violet, brown, magenta, slate, charcoal
 * and mauve. One colour per hue family, so neighbouring lanes never look alike; `LaneColorsTest` checks their
 * distance. No orange, amber or red: those belong to the overdue marking and the error indicator. The server keeps a
 * copy of [lightAccents] to pick the colour farthest from a lane's neighbours; a backend test compares the two.
 */
private val lightAccents = listOf(
    0xFF1E65AA, 0xFF337266, 0xFF2F761F, 0xFF73389B, 0xFFB0306F, 0xFF1D2999,
    0xFF7B41E1, 0xFF704F3F, 0xFFB403A2, 0xFF39515F, 0xFF2D2E30, 0xFF7F5E7A,
)

private val darkAccents = listOf(
    0xFFA2CEFF, 0xFF6ED8C3, 0xFFAEEBA2, 0xFFC8A0E9, 0xFFF48FB1, 0xFF869AD5,
    0xFFA787FD, 0xFFB4978A, 0xFFE878D5, 0xFF9EB5C3, 0xFFE2E3E5, 0xFFE4BDDE,
)

val lightLanePalette: List<LaneColor> = lightAccents.map {
    val accent = Color(it)
    LaneColor(
        accent,
        onAccent = Color.White,
        container = lerp(Color.White, accent, 0.12f),
        highContainer = lerp(LIGHT_CARD_SURFACE, accent, 0.24f),
    )
}

val darkLanePalette: List<LaneColor> = darkAccents.map {
    val accent = Color(it)
    LaneColor(
        accent,
        onAccent = Color(0xFF111318),
        container = lerp(DARK_LANE_SURFACE, accent, 0.14f),
        // Weaker than in the light theme, so the light body text keeps 4.5:1 on the lighter background
        highContainer = lerp(DARK_CARD_SURFACE, accent, 0.20f),
    )
}

/** The palette of the current theme, set by [KanbanTheme]. */
val LocalLanePalette = staticCompositionLocalOf { lightLanePalette }

/** The colour for a lane's `colorIndex`; `null` (lane `Offen`) and unknown indices give `null`, the neutral look. */
fun List<LaneColor>.forIndex(colorIndex: Int?): LaneColor? = colorIndex?.let { getOrNull(it) }

/** [forIndex] with the current theme's palette. */
@Composable
fun laneColor(colorIndex: Int?): LaneColor? = LocalLanePalette.current.forIndex(colorIndex)
