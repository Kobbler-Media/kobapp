package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * libVLC fetches the playlist itself and never shows anyone the header that says why the
 * server gave up on it; a library stream that is given up on asks the server once.
 */
class StreamFailureReasonTest {

    private val reason = "Playback stalled. Try again, or check the file for damage."
    private val streamPath = "/api/v1/admin/playback/sessions/dead-1/master.m3u8"
    private val asked = AtomicInteger()

    private fun stub() = StubServer(
        mapOf(
            streamPath to { ex: HttpExchange ->
                asked.incrementAndGet()
                ex.responseHeaders.add("X-Kobbler-Error", reason)
                """{"error":"transcode_stalled","message":"segment 41 never appeared"}"""
            },
        ),
        codes = mapOf(streamPath to 500),
    )

    private fun watching(stub: StubServer, type: String = "movie") = GlobalPlayerState().apply {
        mediaType = type
        mediaId = "mov-1"
        sessionId = "dead-1"
        title = "Project Hail Mary"
        lastStreamUrl = stub.url + streamPath
    }

    private fun GlobalPlayerState.assertToldWhy() {
        assertEquals(reason, failureHelp?.summary)
        assertEquals(1, asked.get(), "the stream should be asked exactly once")
    }

    @Test
    fun `a spent reconnect budget names the server's reason`() = runTest {
        stub().use { stub ->
            val gps = watching(stub)
            repeat(MAX_RECOVERIES_IN_WINDOW) { gps.spendRecoveryBudget() }
            gps.recoverPlayback(FakePlayer().apply { playStalls = true }, KobblerApi(HttpClient(), stub.url, "token"))
            gps.assertToldWhy()
        }
    }

    @Test
    fun `a reconnect that finds nothing to reopen names the server's reason`() = runTest {
        stub().use { stub ->
            val gps = watching(stub)
            gps.recoverPlayback(FakePlayer().apply { playStalls = true }, KobblerApi(HttpClient(), stub.url, "token"))
            gps.assertToldWhy()
        }
    }

    @Test
    fun `a player failure on a stream that cannot be rebuilt names the server's reason`() {
        stub().use { stub ->
            val gps = watching(stub, type = "recording")
            val player = FakePlayer()
            runBlocking {
                val watcher = launch(Dispatchers.Default) { gps.watchPlayback(player, KobblerApi(HttpClient(), stub.url, "token")) }
                delay(100)
                player.error.value = RuntimeException("VLC playback error")
                withTimeout(10_000) { while (gps.failureHelp == null) delay(20) }
                watcher.cancel()
            }
            gps.assertToldWhy()
        }
    }
}
