@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

// Two frames: the first recomposes and drops the text field's hidden input, the second sees where the focus went.
// The canvas lives in the shadow root of the viewport's host element (ComposeViewport on the body).
private fun focusCanvasWhenLost(): Unit = js(
    """{
    const refocus = () => {
        const active = document.activeElement;
        if (active !== null && active !== document.body) return;
        for (const host of document.body.querySelectorAll('div')) {
            const canvas = host.shadowRoot?.querySelector('canvas');
            if (canvas) { canvas.focus(); return; }
        }
    };
    requestAnimationFrame(() => requestAnimationFrame(refocus));
}""",
)

actual fun restoreKeyboardFocus() = focusCanvasWhenLost()
