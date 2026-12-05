@file:OptIn(ExperimentalWasmJsInterop::class)

package at.elitezettl.kanban.client.auth

import io.ktor.http.parseQueryString
import kotlinx.browser.window
import kotlin.js.ExperimentalWasmJsInterop

/** The page's address: the redirect back from Keycloak lands on the start address with `code` and `state`. */
class BrowserNavigator : Navigator {
    override val redirectUri: String
        get() = window.location.origin + "/"

    override fun path(): String = window.location.pathname

    override fun query(): Map<String, String> {
        val parameters = parseQueryString(window.location.search.removePrefix("?"))
        return parameters.names().associateWith { parameters[it].orEmpty() }
    }

    override fun replaceAddress(path: String, query: String) {
        window.history.replaceState(null, "", if (query.isEmpty()) path else "$path?$query")
    }

    override fun pushAddress(path: String) {
        window.history.pushState(null, "", path)
    }

    override fun onAddressChange(listener: () -> Unit) {
        window.addEventListener("popstate", { listener() })
    }

    override fun go(url: String) {
        window.location.assign(url)
    }

    override fun open(url: String) {
        window.open(url, "_blank", "noopener")
    }
}
