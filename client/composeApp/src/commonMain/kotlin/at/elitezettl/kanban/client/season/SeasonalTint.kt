package at.elitezettl.kanban.client.season

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * A season's colours for the two areas the decoration may tint: the [header] and the [background] of the board
 * around and between the lanes. Lanes, cards and controls keep the colours of the theme, so every contrast rule of the
 * board stays as it is; `SeasonalTintTest` checks the header and board texts on both tints.
 */
@Immutable
data class SeasonalTint(val header: Color, val background: Color)

/** How opaque a lane is during a season, so the board's decoration shows through it; cards stay opaque. */
const val SEASONAL_LANE_ALPHA = 0.6f

/** The lane background [container], translucent while a [decoration] is shown. */
fun seasonalLane(container: Color, decoration: DecorationState?): Color =
    if (decoration == null) container else container.copy(alpha = container.alpha * SEASONAL_LANE_ALPHA)

fun seasonalTint(season: Season, dark: Boolean): SeasonalTint = if (dark) {
    when (season) {
        Season.CHRISTMAS -> SeasonalTint(Color(0xFF3B1218), Color(0xFF0C1726))
        Season.NEW_YEAR -> SeasonalTint(Color(0xFF2C2410), Color(0xFF0B0D1C))
        Season.EASTER -> SeasonalTint(Color(0xFF2B2A12), Color(0xFF111E17))
        Season.CARNIVAL -> SeasonalTint(Color(0xFF2E1533), Color(0xFF141029))
        Season.VALENTINE -> SeasonalTint(Color(0xFF3A1122), Color(0xFF1C0F16))
        Season.HALLOWEEN -> SeasonalTint(Color(0xFF2F1A07), Color(0xFF110D18))
    }
} else {
    when (season) {
        Season.CHRISTMAS -> SeasonalTint(Color(0xFFF7D9D5), Color(0xFFEAF2EC))
        Season.NEW_YEAR -> SeasonalTint(Color(0xFFFFF0CC), Color(0xFFF3F0E8))
        Season.EASTER -> SeasonalTint(Color(0xFFFFF5C4), Color(0xFFEDF7E8))
        Season.CARNIVAL -> SeasonalTint(Color(0xFFFBE1F5), Color(0xFFF0EDFB))
        Season.VALENTINE -> SeasonalTint(Color(0xFFFFDCE5), Color(0xFFFBEEF2))
        Season.HALLOWEEN -> SeasonalTint(Color(0xFFFFE2C4), Color(0xFFF1EDF5))
    }
}
