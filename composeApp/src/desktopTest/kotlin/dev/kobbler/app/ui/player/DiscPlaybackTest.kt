package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A Blu-ray image opens at the title the server named, and an extra on it stays that extra. */
class DiscPlaybackTest {

    private val sessions = "/api/v1/admin/playback/sessions"
    private val minting = mapOf(sessions to { _: HttpExchange ->
        """{"session_id":"s2","direct_url":"http://127.0.0.1:1/s2","method":"remux"}"""
    })

    private fun watchingExtra() = GlobalPlayerState().apply {
        mediaType = "movie"
        mediaId = "mov-1"
        sessionId = "dead-1"
        discExtra = 250
    }

    @Test
    fun `a disc image opens at the playlist the server named`() {
        StubServer(emptyMap()).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val player = FakePlayer().apply { state.value = PlayerState.PAUSED; durationMs.value = 60_000 }
            val session = KobblerApi.StreamSession(url = "http://127.0.0.1:1/direct", sessionId = "s1", discPlaylist = 800)
            runBlocking {
                GlobalPlayerState().load(
                    player = player, api = api, type = "movie", id = "mov-1",
                    streamUrl = session.url, newSessionId = session.sessionId,
                    newTitle = "T", newSubtitle = null, newPosterUrl = null, newLogoUrl = null,
                    destination = null, session = session,
                )
            }
            assertEquals(DiscStart.Title(800), player.loadedSource?.disc)
        }
    }

    @Test
    fun `a lost extra reopens as the extra, not the film`() = runTest {
        StubServer(minting).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val gps = watchingExtra()
            val player = FakePlayer().apply { playStalls = true; durationMs.value = 120_000; currentMs.value = 30_000 }

            assertTrue(gps.recoverPlayback(player, api))

            val sent = Json.parseToJsonElement(stub.requestBodies.getValue(sessions)).jsonObject
            assertEquals(JsonPrimitive(250), sent["disc_playlist"])
            assertEquals(250, gps.discExtra)
        }
    }

    @Test
    fun `an extra saves no place in the film`() = runTest {
        val progress = "/api/v1/admin/movies/mov-1/watch-state/position"
        StubServer(mapOf(progress to { _: HttpExchange -> "{}" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            watchingExtra().reportProgress(api, "movie", "mov-1", 600_000, finished = true)
            assertFalse(progress in stub.requestBodies)
        }
    }
}
