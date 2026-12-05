package at.elitezettl.kanban.client.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import at.elitezettl.kanban.client.markdown.HighlightColor

/** Background colours of `==…==` highlights, one per [HighlightColor]. */
@Immutable
data class HighlightPalette(val colors: List<Color>) {
    operator fun get(color: HighlightColor): Color = colors[color.ordinal]
}

/**
 * Muted tints, so the card text keeps its contrast on them. Each one stays clearly apart from the overdue card
 * background (red, orange and brown are more saturated), so a highlight is not read as the overdue marking.
 */
val lightHighlightPalette = HighlightPalette(
    listOf(0xFFFFB8B8, 0xFFFFCF99, 0xFFFFF08A, 0xFFC8EFC0, 0xFFC9DFFF, 0xFFE6D2FF, 0xFFDCC3AE, 0xFFDCDDE0).map(::Color),
)

val darkHighlightPalette = HighlightPalette(
    listOf(0xFF6E2A2A, 0xFF7A3E00, 0xFF4D5512, 0xFF27552C, 0xFF1F4470, 0xFF4E2F70, 0xFF5A4232, 0xFF4A4D55).map(::Color),
)

/** The highlight palette of the current theme, set by [KanbanTheme]. */
val LocalHighlightPalette = staticCompositionLocalOf { lightHighlightPalette }
