package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.PlayerState
import dev.kobbler.kobplayer.TrackInfo
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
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
        discStart = DiscStart.Title(250)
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
            assertEquals(DiscStart.Title(250), gps.discStart)
        }
    }

    @Test
    fun `the disc's menus open on the whole image, from its start`() = runTest {
        val disc = mapOf(sessions to { _: HttpExchange ->
            """{"session_id":"s1","direct_url":"http://127.0.0.1:1/direct","method":"direct_play","duration_seconds":5400,"disc":{"format":"bluray","playlist":800},"chapters":[{"index":0,"start_seconds":0,"end_seconds":60}]}"""
        })
        StubServer(disc).use { stub ->
            val gps = GlobalPlayerState()
            val player = FakePlayer().apply { durationMs.value = 60_000; selectedSubtitleTrack.value = TrackInfo("4609", "English") }
            gps.playDiscMenus(player, KobblerApi(HttpClient(), stub.url, "token"), Movie(id = "mov-1", title = "T", year = 2020, posterUrl = ""))
            withContext(Dispatchers.Main) { repeat(10) { yield() } }
            assertEquals(false, player.loadedSource?.subtitlesOff, "the disc picks its subtitles")
            assertEquals("4609", player.selectedSubtitleTrack.value?.id)
            assertEquals(DiscStart.Menus, player.loadedSource?.disc)
            assertEquals(null, player.loadedSource?.startTimeSec)
            assertEquals(emptyList(), gps.chapters)
        }
    }

    @Test
    fun `a disc from its menus saves a place only in the film`() = runTest {
        val progress = "/api/v1/admin/movies/mov-1/watch-state/position"
        fun saved(film: Boolean, menu: DiscMenu, finished: Boolean = false, mirror: Boolean = true) = StubServer(mapOf(progress to { _: HttpExchange -> "{}" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val gps = GlobalPlayerState().apply { discStart = DiscStart.Menus; discPlaysFilm = film; discMenu = menu }
            runBlocking { gps.reportProgress(api, "movie", "mov-1", 600_000, finished, mirror) }
            progress in stub.requestBodies
        }
        assertTrue(saved(film = true, DiscMenu.Hidden))
        assertFalse(saved(film = false, DiscMenu.Hidden))
        assertTrue(saved(film = true, DiscMenu.Showing))
        assertFalse(saved(film = true, DiscMenu.Showing, mirror = false), "the clock may be a menu's that has just come up")
        assertFalse(saved(film = true, DiscMenu.Hidden, finished = true))
    }

    @Test
    fun `leaving a disc's menu saves no place, though the player forgets the disc at once`() = runTest {
        val progress = "/api/v1/admin/movies/mov-1/watch-state/position"
        fun saved(start: DiscStart?) = StubServer(mapOf(progress to { _: HttpExchange -> "{}" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val gps = GlobalPlayerState().apply { mediaType = "movie"; mediaId = "mov-1"; discStart = start }
            runBlocking {
                withContext(Dispatchers.Main) {
                    gps.reportOnExit(api, FakePlayer().apply { currentMs.value = 8_000 })
                    gps.stop(FakePlayer(), api, gps.teardownScope)
                }
                gps.teardownScope.coroutineContext.job.children.toList().joinAll()
            }
            progress in stub.requestBodies
        }
        assertTrue(saved(start = null))
        assertFalse(saved(DiscStart.Menus))
        assertFalse(saved(DiscStart.Title(250)))
    }

    @Test
    fun `the film is told from a menu by its length`() = runTest {
        val gps = GlobalPlayerState().apply {
            discStart = DiscStart.Menus
            streamSession = KobblerApi.StreamSession(url = "u", sessionId = "s", durationSeconds = 5_400.0)
        }
        val player = FakePlayer()
        val watch = launch { gps.watchDiscForFilm(player) }
        for ((lengthMs, film) in listOf(30_000L to false, 5_400_900L to true, 0L to false)) {
            player.durationMs.value = lengthMs
            testScheduler.runCurrent()
            assertFalse(gps.discPlaysFilm, "$lengthMs: the clock may still be the menu's")
            testScheduler.advanceTimeBy(20_000)
            assertEquals(film, gps.discPlaysFilm, "$lengthMs")
        }
        watch.cancel()
    }

    @Test
    fun `a menu as long as the film is not the film`() = runTest {
        val gps = GlobalPlayerState().apply {
            discStart = DiscStart.Menus
            streamSession = KobblerApi.StreamSession(url = "u", sessionId = "s", durationSeconds = 5_400.0)
        }
        val player = FakePlayer()
        val watch = launch { gps.watchDiscForFilm(player) }
        fun afterwards(menu: DiscMenu, ms: Long): Boolean {
            player.discMenu.value = menu
            testScheduler.runCurrent()
            testScheduler.advanceTimeBy(ms)
            return gps.discPlaysFilm
        }
        player.durationMs.value = 5_400_000
        assertFalse(afterwards(DiscMenu.Showing, 60_000))
        assertFalse(afterwards(DiscMenu.Hidden, 5_000), "the clock may still be the menu's")
        assertTrue(afterwards(DiscMenu.Hidden, 20_000))
        assertTrue(afterwards(DiscMenu.Showing, 20_000), "a pop-up over the film")
        watch.cancel()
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
