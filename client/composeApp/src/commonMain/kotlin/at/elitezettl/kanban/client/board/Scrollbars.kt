package at.elitezettl.kanban.client.board

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A vertical scrollbar for [state], draggable with the mouse. Shown only on a device with a mouse
 * ([hasFinePointer]) and while the content does not fit; otherwise it takes no space. Never used in kiosk mode.
 */
@Composable
expect fun VerticalScrollbarFor(state: ScrollState, modifier: Modifier = Modifier)

/** The horizontal counterpart of [VerticalScrollbarFor]. */
@Composable
expect fun HorizontalScrollbarFor(state: ScrollState, modifier: Modifier = Modifier)

/** Whether the device has a mouse or another fine pointer, read once at start; touch-only devices get no scrollbars. */
expect fun hasFinePointer(): Boolean

/** Thickness of a scrollbar; the gutters it sits in are at least this wide. */
val SCROLLBAR_THICKNESS = 6.dp

/** The content does not fit: [ScrollState.maxValue] is known (not [Int.MAX_VALUE] before layout) and above zero. */
internal fun overflows(maxValue: Int): Boolean = maxValue in 1..<Int.MAX_VALUE
