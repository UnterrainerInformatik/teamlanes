@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/** The instant as the number `YYYYMMDDHHMM` in the browser's time zone, `-1` when it cannot be parsed; no object crosses the Wasm boundary. */
private fun stampNumber(iso: String): Double =
    js("(function(d){ return isNaN(d) ? -1 : (((d.getFullYear() * 100 + d.getMonth() + 1) * 100 + d.getDate()) * 100 + d.getHours()) * 100 + d.getMinutes(); })(new Date(iso))")

/** Today as `YYYYMMDD`, a number, so no object crosses the Wasm boundary. */
private fun todayNumber(): Int =
    js("(function(d){ return d.getFullYear() * 10000 + (d.getMonth() + 1) * 100 + d.getDate(); })(new Date())")

actual fun localStamp(isoInstant: String): LocalStamp? {
    val number = stampNumber(isoInstant)
    if (number < 0) return null
    val stamp = number.toLong()
    val date = stamp / 10000
    return LocalStamp(
        CalendarDay((date / 10000).toInt(), (date / 100 % 100).toInt(), (date % 100).toInt()),
        (stamp / 100 % 100).toInt(),
        (stamp % 100).toInt(),
    )
}

actual fun localToday(): CalendarDay = todayNumber().let { CalendarDay(it / 10000, it / 100 % 100, it % 100) }
