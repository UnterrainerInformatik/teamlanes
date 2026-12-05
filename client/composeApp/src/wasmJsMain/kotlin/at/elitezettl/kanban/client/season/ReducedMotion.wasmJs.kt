@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client.season

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

private fun matchesReducedMotion(): Boolean = js("window.matchMedia('(prefers-reduced-motion: reduce)').matches")

actual fun prefersReducedMotion(): Boolean = matchesReducedMotion()
