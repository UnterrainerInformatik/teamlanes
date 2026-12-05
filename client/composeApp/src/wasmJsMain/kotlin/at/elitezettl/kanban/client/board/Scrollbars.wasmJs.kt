@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client.board

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

private fun matchesFinePointer(): Boolean = js("window.matchMedia('(any-pointer: fine)').matches")

private val finePointer: Boolean by lazy { matchesFinePointer() }

actual fun hasFinePointer(): Boolean = finePointer

@Composable
actual fun VerticalScrollbarFor(state: ScrollState, modifier: Modifier) {
    if (!finePointer || !overflows(state.maxValue)) return
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = scrollbarStyle())
}

@Composable
actual fun HorizontalScrollbarFor(state: ScrollState, modifier: Modifier) {
    if (!finePointer || !overflows(state.maxValue)) return
    HorizontalScrollbar(rememberScrollbarAdapter(state), modifier, style = scrollbarStyle())
}

/** The theme's outline colour, faint at rest and stronger on hover, so the bar fits the light and the dark theme. */
@Composable
private fun scrollbarStyle(): ScrollbarStyle {
    val outline = MaterialTheme.colorScheme.outline
    return ScrollbarStyle(
        minimalHeight = 24.dp,
        thickness = SCROLLBAR_THICKNESS,
        shape = RoundedCornerShape(SCROLLBAR_THICKNESS / 2),
        hoverDurationMillis = 200,
        unhoverColor = outline.copy(alpha = 0.45f),
        hoverColor = outline.copy(alpha = 0.85f),
    )
}
