package at.elitezettl.kanban.client

import kotlinx.coroutines.delay

/** Time between two checks of the client version. */
const val VERSION_CHECK_MILLIS = 60_000L

/**
 * Reloads the wall screen when a new client build is deployed. [fetchVersion] returns the version the server names
 * now, or `null` when the check failed (deploy in progress, no version file); `null` is ignored. The first version is
 * remembered; the first later one that differs calls [reload] once and ends the watch.
 */
class VersionWatcher(
    private val fetchVersion: suspend () -> String?,
    private val reload: () -> Unit,
) {
    suspend fun run() {
        var started: String? = null
        while (true) {
            val current = fetchVersion()
            if (current != null) {
                if (started == null) started = current
                else if (current != started) {
                    reload()
                    return
                }
            }
            delay(VERSION_CHECK_MILLIS)
        }
    }
}
