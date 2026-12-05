package at.elitezettl.kanban.client

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class VersionWatcherTest {

    /** Answers [answers] one per check (the last one repeats) and counts the checks and reloads. */
    private class Server(private val answers: List<String?>) {
        var checks = 0
        var reloads = 0
        val watcher = VersionWatcher(fetchVersion = { answers[minOf(checks++, answers.lastIndex)] }, reload = { reloads++ })
    }

    /** Runs the watcher for [minutes] of virtual time. */
    private fun TestScope.watch(server: Server, minutes: Int) {
        val job = launch { server.watcher.run() }
        runCurrent()
        advanceTimeBy(minutes * VERSION_CHECK_MILLIS)
        runCurrent()
        job.cancel()
    }

    @Test
    fun sameVersionNeverReloads() = runTest {
        val server = Server(listOf("a"))
        watch(server, 10)
        assertEquals(0, server.reloads)
        assertEquals(11, server.checks)
    }

    @Test
    fun changedVersionReloadsOnce() = runTest {
        val server = Server(listOf("a", "a", "b"))
        watch(server, 10)
        assertEquals(1, server.reloads)
        assertEquals(3, server.checks)
    }

    @Test
    fun failedChecksAreIgnored() = runTest {
        val server = Server(listOf(null, "a", null, null, "a"))
        watch(server, 10)
        assertEquals(0, server.reloads)
    }

    @Test
    fun firstVersionAfterFailuresIsRememberedWithoutReload() = runTest {
        val early = Server(listOf(null, null, "a", null, "b"))
        watch(early, 3)
        assertEquals(0, early.reloads)
        val later = Server(listOf(null, null, "a", null, "b"))
        watch(later, 10)
        assertEquals(1, later.reloads)
        assertEquals(5, later.checks)
    }

    @Test
    fun withoutVersionFileNeverReloads() = runTest {
        val server = Server(listOf(null))
        watch(server, 10)
        assertEquals(0, server.reloads)
    }
}
