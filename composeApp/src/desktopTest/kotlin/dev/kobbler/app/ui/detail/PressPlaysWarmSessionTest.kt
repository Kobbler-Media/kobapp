package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.player.FakePlayer
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.InlineEpisodePlayer
import dev.kobbler.app.ui.player.InlineMoviePlayer
import dev.kobbler.app.ui.player.InlineTvPlayer
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

private val resumable = Movie(
    id = "m1", title = "Movie", year = 2020, posterUrl = "",
    filePath = "/library/movie.mkv", runtimeMinutes = 100, watchPositionSeconds = 1_200,
)

private val resumableShow = TvShow(
    id = "show-1", title = "Show", year = 2020, posterUrl = "",
    seasons = listOf(
        Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = "/e1.mkv", runtimeMinutes = 50, watchProgress = 0.4f))),
    ),
    continueEpisode = ContinueEpisode(seasonIdx = 0, episodeIdx = 0, episodeId = "ep-1", positionSeconds = 1_200),
)

/**
 * A detail page mints a session as it opens, and keeps it warm, so the press it is waiting
 * for opens at once. The press minted another and closed the warm one: a server round trip
 * — over half a second on a TV box — spent on every play from a detail page.
 */
@OptIn(ExperimentalTestApi::class)
class PressPlaysWarmSessionTest {

    private class Case(val name: String, val mediaId: String, val page: @Composable (KobblerApi, GlobalPlayerState) -> Unit)

    private val cases = listOf(
        Case("movie", "m1") { api, gps ->
            InlineMoviePlayer(
                movie = resumable, api = api, formFactor = FormFactor.TV,
                player = FakePlayer().also { it.durationMs.value = 6_000_000 }, gps = gps, onBack = {},
            )
        },
        Case("episode", "ep-1") { api, gps ->
            InlineTvPlayer(
                show = resumableShow, api = api, formFactor = FormFactor.TV,
                player = FakePlayer().also { it.durationMs.value = 3_000_000 }, gps = gps, onBack = {},
            )
        },
        Case("episode page", "ep-1") { api, gps ->
            InlineEpisodePlayer(
                page = EpisodePage(resumableShow, 0, 0), api = api, formFactor = FormFactor.TV,
                player = FakePlayer().also { it.durationMs.value = 3_000_000 }, gps = gps, onBack = {}, onOpenShow = {}, onOpenEpisode = {},
            )
        },
    )

    @Test
    fun resumePlaysTheSessionThePageWarmed() {
        val wasted = mutableListOf<String>()
        for (case in cases) runUiTest {
            val minted = CopyOnWriteArrayList<String>()
            val closed = CopyOnWriteArrayList<String>()
            StubServer(
                mapOf(
                    "/api/v1/admin/playback/sessions" to { ex: HttpExchange ->
                        if (ex.requestMethod == "DELETE") {
                            closed += ex.requestURI.path.substringAfterLast('/')
                            "{}"
                        } else {
                            val id = "s${minted.size + 1}"
                            minted += id
                            """{"session_id":"$id","direct_url":"/api/v1/admin/stream/$id/play","method":"direct"}"""
                        }
                    },
                    "/api/v1/admin/movies/m1/watch-state" to { _ -> """{"watched":false,"position_seconds":1200}""" },
                    "/api/v1/admin/tv/episodes/ep-1/watch-state" to { _ -> """{"watched":false,"position_seconds":1200}""" },
                ),
            ).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val gps = GlobalPlayerState()
                setContent { case.page(api, gps) }
                waitUntil(timeoutMillis = UiTimeoutMs) { minted.isNotEmpty() }
                waitForIdle()
                onNodeWithText("Resume").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == case.mediaId && gps.isFullscreen }
                if (minted.toList() != listOf("s1") || gps.sessionId != "s1" || closed.isNotEmpty()) {
                    wasted += "${case.name}: minted $minted, playing ${gps.sessionId}, closed $closed"
                }
                assertEquals(1_200_000L, gps.pendingSeekMs, "${case.name} lost its place")
            }
        }
        if (wasted.isNotEmpty()) fail("the warm session was thrown away: ${wasted.joinToString("; ")}")
    }
}
