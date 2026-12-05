@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client

import kotlinx.browser.localStorage
import kotlin.js.ExperimentalWasmJsInterop

class BrowserPreferences : Preferences {
    override fun get(key: String): String? = localStorage.getItem(key)
    override fun set(key: String, value: String?) {
        if (value == null) localStorage.removeItem(key) else localStorage.setItem(key, value)
    }
}
