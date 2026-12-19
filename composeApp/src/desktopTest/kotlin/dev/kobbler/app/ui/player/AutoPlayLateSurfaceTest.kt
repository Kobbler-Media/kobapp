package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import io.ktor.client.HttpClient
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.fail

private val libraryMovie = Movie(id = "m1", title = "Movie", year = 2020, posterUrl = "", filePath = "/library/movie.mkv")

private val libraryShow = TvShow(
    id = "show-1", title = "Show", year = 2020, posterUrl = "",
    seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = "/e1.mkv")))),
)

/**
 * A load waits for the video surface before it opens the stream, and a player raised by a
 * fresh page has none for the first second. An autoplay that took the title as loaded the
 * moment the load named it called play() inside that wait: VLC restarted the title it held
 * before — a session already closed — and the load that followed paused the real one.
 */
@OptIn(ExperimentalTestApi::class)
class AutoPlayLateSurfaceTest {

    private class Case(val name: String, val mediaId: String, val page: @Composable (KobblerApi, FakePlayer?, GlobalPlayerState) -> Unit)

    private val cases = listOf(
        Case("movie", "m1") { api, player, gps ->
            InlineMoviePlayer(movie = libraryMovie, api = api, formFactor = FormFactor.TV, player = player, gps = gps, autoPlay = true, onBack = {})
        },
        Case("episode", "ep-1") { api, player, gps ->
            InlineTvPlayer(
                show = libraryShow, api = api, formFactor = FormFactor.TV, player = player, gps = gps,
                autoPlay = true, onBack = {},
            )
        },
    )

    private fun server() = StubServer(
        mapOf(
            "/api/v1/admin/playback/sessions" to { _ -> """{"session_id":"s1","direct_url":"/api/v1/admin/stream/s1/play","method":"direct"}""" },
            "/api/v1/admin/movies/m1/watch-state" to { _ -> """{"watched":false,"position_seconds":0}""" },
            "/api/v1/admin/tv/episodes/ep-1/watch-state" to { _ -> """{"watched":false,"position_seconds":0}""" },
        ),
    )

    /** A cold start can have the page up before the player is built. */
    @Test
    fun autoplayWaitsForThePlayerAndIsSpentOnce() {
        for (case in cases) runUiTest {
            server().use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val player = FakePlayer().also { it.durationMs.value = 6_000_000 }
                val built = mutableStateOf<FakePlayer?>(null)
                val gps = GlobalPlayerState()
                setContent { case.page(api, built.value, gps) }
                waitForIdle()
                Thread.sleep(1_000)
                runOnIdle { built.value = player }
                waitUntil("${case.name} plays", UiTimeoutMs) { player.calls.lastOrNull { it == "play" || it == "pause" } == "play" && !gps.isStarting }

                runOnIdle { gps.stop(player, api, gps.teardownScope) }
                waitForIdle()
                Thread.sleep(1_500)
                waitForIdle()
                assertNull(gps.mediaId, "${case.name}: the player came back after it was closed")
                assertFalse(gps.isStarting, "${case.name}: left loading with nothing to start it")
            }
        }
    }

    @Test
    fun autoplayPlaysTheTitleItOpened() {
        val wrong = mutableListOf<String>()
        for (case in cases) runUiTest {
            server().use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val player = FakePlayer().also {
                    it.durationMs.value = 6_000_000
                    it.videoOutputReady.value = false
                }
                val gps = GlobalPlayerState()
                setContent { case.page(api, player, gps) }
                waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == case.mediaId }
                thread { Thread.sleep(500); player.videoOutputReady.value = true }
                waitUntil(timeoutMillis = UiTimeoutMs) { "load" in player.calls }
                waitForIdle()
                Thread.sleep(300)
                waitForIdle()
                val transport = player.calls.filter { it == "load" || it == "play" || it == "pause" }
                if (transport.firstOrNull() != "load" || transport.last() != "play") wrong += "${case.name}: $transport"
            }
        }
        if (wrong.isNotEmpty()) fail("played before the stream was open, or left it paused: ${wrong.joinToString("; ")}")
    }
}
