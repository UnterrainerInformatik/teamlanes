package at.elitezettl.kanban.client.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LOGO_TOP = Color(0xFF2F7FD6)
private val LOGO_BOTTOM = Color(0xFF173F7A)
private val LOGO_ACCENT = Color(0xFFFFB547)

/** Cards per lane of the logo, each as (top, height) in units of the 32-unit grid of `favicon.svg`. */
private val LOGO_LANES = listOf(
    listOf(7f to 5f, 13.5f to 5f, 20f to 5f),
    listOf(7f to 5f, 13.5f to 5f),
    listOf(7f to 5f),
)

/**
 * The TeamLanes logo: three lanes holding cards on a blue tile, the first card of the last lane in the accent colour.
 * Drawn on the same 32-unit grid as `favicon.svg`, so both look alike.
 */
@Composable
fun TeamLanesLogo(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 32f
        drawRoundRect(
            brush = Brush.linearGradient(listOf(LOGO_TOP, LOGO_BOTTOM), Offset.Zero, Offset(0f, this.size.height)),
            cornerRadius = CornerRadius(7f * unit),
        )
        LOGO_LANES.forEachIndexed { lane, cards ->
            val left = (4.5f + lane * 8.25f) * unit
            drawRoundRect(
                color = Color.White.copy(alpha = 0.18f),
                topLeft = Offset(left, 4.5f * unit),
                size = Size(6.5f * unit, 23f * unit),
                cornerRadius = CornerRadius(1.75f * unit),
            )
            cards.forEachIndexed { index, (top, height) ->
                drawRoundRect(
                    color = if (lane == 2 && index == 0) LOGO_ACCENT else Color.White,
                    topLeft = Offset(left + 0.75f * unit, top * unit),
                    size = Size(5f * unit, height * unit),
                    cornerRadius = CornerRadius(1.1f * unit),
                )
            }
        }
    }
}
