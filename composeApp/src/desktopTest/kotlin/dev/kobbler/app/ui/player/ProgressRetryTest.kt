package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

private const val POSITION = "/api/v1/admin/movies/mov-1/watch-state/position"

/**
 * A save that did not reach the server must not count as saved: the pause or exit right
 * after it was skipped as a repeat, and the end-of-title watched mark was dropped with the
 * player that made it.
 */
class ProgressRetryTest {

    private class Rig(failing: (attempt: Int) -> Int?, backoff: Duration, answerAfterMs: Long = 0) : AutoCloseable {
        val attempts = AtomicInteger()
        val stub = StubServer(
            routes = mapOf(POSITION to { _ -> Thread.sleep(answerAfterMs); "{}" }),
            codeFor = { path, _ -> if (path == POSITION) failing(attempts.incrementAndGet()) else null },
        )
        val api = KobblerApi(HttpClient(), stub.url, "token")
        val state = GlobalPlayerState(PendingSaves(ProgressSaveScope) { backoff })
        override fun close() = stub.close()
    }

    private fun StubServer.savedSeconds(): Int? =
        Regex("\"position_seconds\":(\\d+)").find(requestBodies[POSITION].orEmpty())?.groupValues?.get(1)?.toInt()

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
        }
        error("timed out waiting for $what")
    }

    @Test
    fun `a save the server refused does not stop the next one`() = Rig({ if (it == 1) 500 else null }, 1.hours).use { rig ->
        runBlocking {
            rig.state.reportProgress(rig.api, "movie", "mov-1", 610_000)
            rig.state.reportProgress(rig.api, "movie", "mov-1", 610_400)
        }
        assertEquals(2, rig.attempts.get())
        assertEquals(610, rig.stub.savedSeconds())
    }

    @Test
    fun `a save that never reached the server does not stop the next one`() {
        val state = GlobalPlayerState(PendingSaves(ProgressSaveScope) { 1.hours })
        runBlocking { state.reportProgress(KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), "movie", "mov-1", 610_000) }
        Rig({ null }, 1.hours).use { rig ->
            runBlocking { state.reportProgress(rig.api, "movie", "mov-1", 610_400) }
            assertEquals(1, rig.attempts.get())
        }
    }

    @Test
    fun `a failed watched mark is retried until it lands`() = Rig({ if (it <= 2) 503 else null }, 20.milliseconds).use { rig ->
        runBlocking { rig.state.reportProgress(rig.api, "movie", "mov-1", 6_000_000, finished = true) }
        waitFor("the retried save") { rig.attempts.get() == 3 }
        Thread.sleep(200)
        assertEquals(3, rig.attempts.get())
        assertEquals(6000, rig.stub.savedSeconds())
        assertEquals("mov-1" to 6000, rig.state.lastSaved)
    }

    @Test
    fun `a watched mark outlives the player that made it`() = Rig({ null }, 20.milliseconds, answerAfterMs = 300).use { rig ->
        val player = CoroutineScope(Dispatchers.Default)
        player.launch { rig.state.reportProgress(rig.api, "movie", "mov-1", 6_000_000, finished = true) }
        waitFor("the save to be sent") { rig.attempts.get() == 1 }
        player.cancel()
        waitFor("the save to land") { rig.state.lastSaved == ("mov-1" to 6000) }
    }

    @Test
    fun `a newer save of the same title stops the retry`() {
        var down = true
        Rig({ if (down) 503 else null }, 20.milliseconds).use { rig ->
            runBlocking { rig.state.reportProgress(rig.api, "movie", "mov-1", 6_000_000, finished = true) }
            down = false
            runBlocking { rig.state.reportProgress(rig.api, "movie", "mov-1", 120_000) }
            val settled = rig.attempts.get()
            Thread.sleep(200)
            assertEquals(settled, rig.attempts.get())
            assertEquals(120, rig.stub.savedSeconds())
        }
    }

    @Test
    fun `a save the server will never take is not retried`() = Rig({ 404 }, 20.milliseconds).use { rig ->
        runBlocking { rig.state.reportProgress(rig.api, "movie", "mov-1", 6_000_000, finished = true) }
        Thread.sleep(200)
        assertEquals(1, rig.attempts.get())
    }
}
