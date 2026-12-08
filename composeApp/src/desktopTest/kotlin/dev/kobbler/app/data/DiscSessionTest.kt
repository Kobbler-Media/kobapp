package dev.kobbler.app.data

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscSessionTest {

    private val sessions = "/api/v1/admin/playback/sessions"

    private fun session(disc: String?) =
        """{"session_id":"s1","method":"direct_play","direct_url":"/x/direct"${disc?.let { ",\"disc\":$it" } ?: ""}}"""

    @Test
    fun `a disc image session names the playlist the player opens`() = runTest {
        StubServer(mapOf(sessions to { _: HttpExchange -> session("""{"format":"bluray","playlist":800}""") })).use { stub ->
            assertEquals(800, KobblerApi(HttpClient(), stub.url, "token").getMovieStreamSession("m1")?.discPlaylist)
        }
        StubServer(mapOf(sessions to { _: HttpExchange -> session(null) })).use { stub ->
            assertNull(KobblerApi(HttpClient(), stub.url, "token").getMovieStreamSession("m1")?.discPlaylist)
        }
    }

    @Test
    fun `an extra asks for its own playlist`() = runTest {
        StubServer(mapOf(sessions to { _: HttpExchange -> session(null) })).use { stub ->
            KobblerApi(HttpClient(), stub.url, "token").getMovieStreamSession("m1", discPlaylist = 250)
            val sent = Json.parseToJsonElement(stub.requestBodies.getValue(sessions)).jsonObject
            assertEquals(JsonPrimitive(250), sent["disc_playlist"])
        }
    }

    @Test
    fun `extras list what the disc holds besides the film`() = runTest {
        val body = """[{"file_id":"f1","disc_playlist":250,"kind":"deleted_scene","name":"The Diner","duration_seconds":61.5}]"""
        StubServer(mapOf("/api/v1/admin/movies/m1/extras" to { _: HttpExchange -> body })).use { stub ->
            val extras = KobblerApi(HttpClient(), stub.url, "token").getMovieExtras("m1")
            assertEquals(listOf(MovieExtra("f1", 250, "deleted_scene", "The Diner", 61.5)), extras)
        }
    }
}
