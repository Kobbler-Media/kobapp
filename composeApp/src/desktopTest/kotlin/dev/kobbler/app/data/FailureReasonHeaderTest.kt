package dev.kobbler.app.data

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * The API names a failure for viewers in X-Kobbler-Error; the body beside it carries codes,
 * paths and ffmpeg output. libVLC fetches streams itself, so kobapp only sees the header if
 * it asks.
 */
class FailureReasonHeaderTest {

    private val reason = "The server couldn't read this file."

    private fun failing(ex: HttpExchange): String {
        ex.responseHeaders.add("X-Kobbler-Error", reason)
        return """{"error":"probe_failed","message":"ffprobe exited 1 on /media/movies/x.mkv"}"""
    }

    @Test
    fun `an API error carries the header's sentence`() = runBlocking {
        val path = "/api/v1/admin/movies/m1"
        StubServer(mapOf(path to ::failing), codes = mapOf(path to 500)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val e = assertFailsWith<ApiException> { api.getMovie("m1") }
            assertEquals(reason, e.viewerReason)
            assertEquals(500, e.statusCode)
        }
    }

    @Test
    fun `a stream that gave up is asked once for its reason`() = runBlocking {
        val dead = "/api/v1/admin/playback/sessions/s1/master.m3u8"
        val fine = "/api/v1/admin/playback/sessions/s2/master.m3u8"
        StubServer(
            mapOf(dead to ::failing, fine to { _: HttpExchange -> "#EXTM3U" }),
            codes = mapOf(dead to 500),
        ).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            assertEquals(reason, api.streamFailureReason(stub.url + dead))
            assertNull(api.streamFailureReason(stub.url + fine))
            assertNull(api.streamFailureReason("https://debrid.example/dl/abc.mkv"), "asked a host that isn't the server")
            assertNull(KobblerApi(HttpClient(), "http://127.0.0.1:1", "t").streamFailureReason("http://127.0.0.1:1/x.m3u8"))
        }
    }
}
