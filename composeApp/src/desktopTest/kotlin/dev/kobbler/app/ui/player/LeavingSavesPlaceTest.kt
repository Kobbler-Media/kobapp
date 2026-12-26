package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.ExperimentalTestApi
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** The place a title is left at is saved by the leaving itself, whichever Back the platform sends. */
@OptIn(ExperimentalTestApi::class)
class LeavingSavesPlaceTest {

    private val path = "/api/v1/admin/movies/mov-1/watch-state/position"

    private fun film() = GlobalPlayerState().apply {
        mediaType = "movie"
        mediaId = "mov-1"
        sessionId = "s1"
        title = "Film"
        isFullscreen = true
    }

    private fun placeAfterBack(formFactor: FormFactor, state: GlobalPlayerState): WatchedPoint? =
        StubServer(mapOf(path to { _: HttpExchange -> "{}" })).use { stub ->
            val player = FakePlayer().apply { currentMs.value = 600_000; durationMs.value = 5_400_000 }
            runBlocking {
                withContext(Dispatchers.Main) { state.back(player, KobblerApi(HttpClient(), stub.url, "token"), formFactor, state.teardownScope) }
                state.teardownScope.coroutineContext.job.children.toList().joinAll()
            }
            assertEquals(state.reportedPositions["mov-1"] != null, path in stub.requestBodies, "$formFactor")
            state.reportedPositions["mov-1"]
        }

    @Test
    fun `back saves where the film stood`() = FormFactor.entries.forEach {
        assertEquals(WatchedPoint(600), placeAfterBack(it, film()), "$it")
    }

    @Test
    fun `back out of a disc saves only a place in its film, with a pop-up over it or not`() {
        fun disc(start: DiscStart, film: Boolean, menu: DiscMenu) = placeAfterBack(FormFactor.Phone, film().apply { discStart = start; discPlaysFilm = film; discMenu = menu })
        assertEquals(WatchedPoint(600), disc(DiscStart.Menus, film = true, DiscMenu.Hidden))
        assertEquals(WatchedPoint(600), disc(DiscStart.Menus, film = true, DiscMenu.Showing))
        assertEquals(null, disc(DiscStart.Menus, film = false, DiscMenu.Showing))
        assertEquals(null, disc(DiscStart.Title(250), film = false, DiscMenu.None))
    }

    @Test
    fun `a film that ran out is left finished, not part-way`() = StubServer(mapOf(path to { _: HttpExchange -> "{}" })).use { stub ->
        runUiTest {
            val gps = film()
            val player = FakePlayer().apply { currentMs.value = 5_390_000; durationMs.value = 5_400_000; state.value = PlayerState.PLAYING; isPlaying.value = true }
            val api = KobblerApi(HttpClient(), stub.url, "token")
            setContent {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.TV) {
                        Box { PersistentVideoSurface(player, gps, api, FormFactor.TV, onToggleFullscreen = null, isFullscreen = true, scope = gps.teardownScope, videoSurface = {}) }
                    }
                }
            }
            waitForIdle()
            player.isPlaying.value = false
            player.state.value = PlayerState.FINISHED
            waitUntil(timeoutMillis = 10_000) { !gps.isFullscreen }
            assertEquals(WatchedPoint(5_400, finished = true), gps.reportedPositions["mov-1"])
        }
    }
}
