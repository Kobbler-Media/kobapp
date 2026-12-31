package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.DiscoverSeason
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.DiscoverDetailScreen
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue

private const val RESOLVE = "/api/v1/admin/stream/resolve"
private const val OPTION = """{"id":"o1","release_title":"Release","debrid_provider":"torrent","debrid_provider_id":"p1","release_key":"h1","cached":true,"availability":"ready"}"""

/** Starting a stream with something else in the mini player, then thinking better of it, leaves that where it was. */
@OptIn(ExperimentalTestApi::class)
class StreamOverAnotherTitleTest {
    private enum class Phase { Resolving, Caching, Cached }

    private val movie = Movie(id = "m1", title = "Movie", year = 2020, posterUrl = "", filePath = null, runtimeMinutes = 100)
    private val show = TvShow(
        id = "show-1", title = "Show", year = 2020, posterUrl = "",
        seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = null)))),
    )
    private val found = DiscoverDetail(
        mediaType = "movie", provider = "tmdb", title = "Found", year = 2021, description = null, posterUrl = "", backdropUrl = null,
        genres = emptyList(), rating = null, cast = emptyList(), network = null, runtime = null, authors = emptyList(), libraryId = null,
        wantStatus = null, isInLibrary = false, identifiers = mapOf("tmdb_id" to "7"), providerId = "7", seasons = emptyList(),
    )
    private val foundShow = found.copy(mediaType = "tv", seasons = listOf(DiscoverSeason(seasonNumber = 1, title = "Season 1", episodeCount = 1, airDate = null)))

    private val pages = mapOf<String, @Composable (KobblerApi, GlobalPlayerState, FakePlayer) -> Unit>(
        "film" to { api, gps, player -> InlineMoviePlayer(movie = movie, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, onBack = {}) },
        "show" to { api, gps, player ->
            InlineTvPlayer(show = show.copy(continueEpisode = dev.kobbler.app.data.ContinueEpisode(0, 0, "ep-1")), api = api, formFactor = FormFactor.Phone, player = player, gps = gps, onBack = {})
        },
        "episode" to { api, gps, player ->
            InlineEpisodePlayer(EpisodePage(show, 0, 0), api, FormFactor.Phone, player, gps, onBack = {}, onOpenShow = {}, onOpenEpisode = {})
        },
        "discovered film" to { api, gps, player -> Discovered(found, api, gps, player) },
        "discovered show" to { api, gps, player -> Discovered(foundShow, api, gps, player) },
    )

    @Composable
    private fun Discovered(detail: DiscoverDetail, api: KobblerApi, gps: GlobalPlayerState, player: FakePlayer) =
        DiscoverDetailScreen(detail = detail, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, onBack = {}, onViewInLibrary = { _, _ -> })

    @Test
    fun `calling it off gives back what was playing`() {
        val wrong = mutableListOf<String>()
        for ((name, page) in pages) for (phase in Phase.entries) runUiTest {
            val gate = CountDownLatch(1)
            val resolves = AtomicInteger()
            StubServer(
                mapOf(
                    "/api/v1/admin/discover/tv/tmdb/7/season/1" to { """{"episodes":[{"episode_number":1,"title":"One"}]}""" },
                    "/api/v1/admin/stream/search" to { """{"options":[$OPTION],"errors":[]}""" },
                    "$RESOLVE/status" to { if (phase == Phase.Cached) """{"status":"ready"}""" else """{"status":"downloading","progress":0.1}""" },
                    RESOLVE to {
                        val first = resolves.incrementAndGet() == 1
                        if (phase == Phase.Resolving || !first) gate.await(60, TimeUnit.SECONDS)
                        if (phase != Phase.Resolving && first) """{"session_id":null,"status":"caching","debrid_provider_id":"p1","torrent_id":"t1"}"""
                        else """{"session_id":"s1","method":"direct_play","direct_url":"/api/v1/admin/stream/s1/play","media_id":"new"}"""
                    },
                ),
            ).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
                val gps = GlobalPlayerState()
                val player = FakePlayer()
                setContent { KobappTheme(formFactor = FormFactor.Phone) { Box(Modifier.fillMaxSize()) { page(api, gps, player) } } }
                runOnIdle {
                    gps.mediaType = "movie"
                    gps.mediaId = "other"
                    gps.title = "Other"
                    gps.isMiniPlayer = true
                    player.isPlaying.value = true
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Stream").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Stream").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) {
                    when (phase) {
                        Phase.Resolving -> resolves.get() == 1
                        Phase.Caching -> gps.cachingProgress != null
                        Phase.Cached -> resolves.get() == 2
                    }
                }
                val shell = gps.isPreparing && gps.isFullscreen && gps.title != "Other"
                val choice = gps.onChooseRelease != null
                runOnIdle { gps.cancelStart(player, api, gps.teardownScope) }
                gate.countDown()
                Thread.sleep(400)
                waitForIdle()
                val now = "shell $shell, choice $choice, media ${gps.mediaId}, title ${gps.title}, preparing ${gps.isPreparing}, fullscreen ${gps.isFullscreen}, loads ${player.calls.count { it == "load" }}"
                if (now != "shell true, choice true, media other, title Other, preparing false, fullscreen false, loads 0") wrong += "$name, $phase: $now"
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `the button of a title that was already open works once it stops`() {
        for ((name, id) in listOf("film" to "m1", "show" to "ep-1", "episode" to "ep-1")) runUiTest {
            StubServer(mapOf("/api/v1/admin/stream/search" to { """{"options":[$OPTION],"errors":[]}""" })).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
                val gps = GlobalPlayerState().apply { mediaType = if (id == "m1") "movie" else "episode"; mediaId = id; isMiniPlayer = true }
                val player = FakePlayer()
                setContent { KobappTheme(formFactor = FormFactor.Phone) { pages.getValue(name)(api, gps, player) } }
                waitForIdle()
                runOnIdle { gps.stop(player, api, gps.teardownScope) }
                waitUntil("$name: Stream comes back", 10_000) { onAllNodesWithText("Stream").fetchSemanticsNodes().isNotEmpty() }
            }
        }
    }
}
