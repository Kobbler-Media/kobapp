package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val RESOLVE = "/api/v1/admin/stream/resolve"
private const val CHOOSE = "Choose another stream"
private const val WAIT_MS = 15_000L

private val movie = Movie(id = "m1", title = "Movie", year = 2020, posterUrl = "", filePath = null, runtimeMinutes = 100, watchPositionSeconds = 600)

private val show = TvShow(
    id = "show-1", title = "Show", year = 2020, posterUrl = "",
    seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = null, watchProgress = 0.1f)))),
    continueEpisode = ContinueEpisode(seasonIdx = 0, episodeIdx = 0, episodeId = "ep-1", positionSeconds = 600),
)

private fun option(hash: String) = """{"id":"$hash","release_title":"Release.$hash","debrid_provider":"torrent",
    "debrid_provider_id":"p1","release_key":"$hash","cached":true,"availability":"ready"}"""

private const val READY = """{"session_id":"sess-1","method":"DirectPlay","direct_url":"/api/v1/admin/stream/sess-1/play",
    "duration_seconds":6000,"subtitles":[],"audio_tracks":[]}"""
private const val CACHING = """{"session_id":null,"status":"caching","debrid_provider_id":"p1","torrent_id":"t1"}"""

@OptIn(ExperimentalTestApi::class)
class DeadStreamTest {
    private enum class Phase { Resolving, Caching, Buffering }

    private class Title(val name: String, val link: String, val continues: List<Boolean> = listOf(false, true), val screen: @Composable (KobblerApi, GlobalPlayerState, FakePlayer, Boolean) -> Unit)

    private val titles = listOf(
        Title("film", "/movies/m1") { api, gps, player, autoPlay ->
            InlineMoviePlayer(movie = movie, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, autoPlay = autoPlay, onBack = {})
        },
        Title("episode", "/tv/show-1") { api, gps, player, autoPlay ->
            InlineTvPlayer(show = show, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, autoPlay = autoPlay, onBack = {})
        },
        Title("episode page", "/tv/show-1", continues = listOf(false)) { api, gps, player, _ ->
            InlineEpisodePlayer(page = EpisodePage(show, 0, 0), api = api, formFactor = FormFactor.Phone, player = player, gps = gps, onBack = {}, onOpenShow = {}, onOpenEpisode = {})
        },
    )

    private class Rig(val gps: GlobalPlayerState, val player: FakePlayer, val stub: StubServer, val dead: CountDownLatch, val searches: AtomicInteger)

    private fun rig(title: Title, phase: Phase, autoPlay: Boolean, press: ComposeUiTest.() -> Unit = { resume() }, check: ComposeUiTest.(Rig) -> Unit) = runUiTest {
        val dead = CountDownLatch(1)
        val searches = AtomicInteger()
        StubServer(
            mapOf(
                "/api/v1/admin/stream/local" to { option("deadhash") },
                "/api/v1/admin/stream/search" to { searches.incrementAndGet(); """{"options":[${option("deadhash")},${option("goodhash")}],"errors":[]}""" },
                RESOLVE to {
                    if (phase == Phase.Resolving) dead.await(60, TimeUnit.SECONDS)
                    if (phase == Phase.Caching) CACHING else READY
                },
            ),
        ).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
            val gps = GlobalPlayerState()
            val player = FakePlayer().apply { playStalls = true }
            if (autoPlay) gps.beginPreparing(id = title.link, newTitle = "Title", newSubtitle = null, newPosterUrl = null, stream = false)
            setContent {
                Box(Modifier.fillMaxSize()) {
                    title.screen(api, gps, player, autoPlay)
                    if (gps.isFullscreen) FullscreenVideoPlayer(
                        player = player, state = gps, api = api, formFactor = FormFactor.Phone,
                        onBack = {}, isFullscreen = true, videoSurface = { },
                    )
                    StreamPickerHost(gps, api)
                }
            }
            waitForIdle()
            if (!autoPlay) press()
            waitUntil(timeoutMillis = WAIT_MS) { stub.requestBodies.containsKey(RESOLVE) }
            when (phase) {
                Phase.Resolving -> Unit
                Phase.Caching -> waitUntil(timeoutMillis = WAIT_MS) { gps.cachingProgress != null }
                Phase.Buffering -> waitUntil(timeoutMillis = WAIT_MS) { gps.mediaId != null && gps.isStarting }
            }
            try {
                check(Rig(gps, player, stub, dead, searches))
            } finally {
                dead.countDown()
            }
        }
    }

    private fun ComposeUiTest.resume() {
        waitUntil(timeoutMillis = WAIT_MS) { onAllNodesWithText("Resume").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Resume").performClick()
    }

    private fun ComposeUiTest.chooseAnother() {
        waitUntil(timeoutMillis = WAIT_MS) { onAllNodesWithText(CHOOSE).fetchSemanticsNodes().isNotEmpty() }
        mainClock.advanceTimeBy(1_000)
        onAllNodesWithText(CHOOSE).onFirst().performClick()
        waitForIdle()
    }

    @Test
    fun `another stream can be chosen at every stage of a start, which ends that start`() {
        val wrong = mutableListOf<String>()
        for (title in titles) for (phase in Phase.entries) for (autoPlay in title.continues) {
            val name = "${title.name}, $phase, ${if (autoPlay) "continued" else "pressed"}"
            runCatching {
                rig(title, phase, autoPlay) { rig ->
                    chooseAnother()
                    waitUntil(timeoutMillis = WAIT_MS) { rig.gps.streamPicker?.result?.options?.size == 2 }
                    val loads = rig.player.calls.count { it == "load" }
                    assertFalse(rig.gps.isPreparing || rig.gps.isStarting, "still starting under the list")
                    assertNull(rig.gps.mediaId, "still holds the dead stream")
                    rig.dead.countDown()
                    Thread.sleep(400)
                    waitForIdle()
                    assertTrue(rig.player.calls.count { it == "load" } == loads, "the dead stream was opened anyway")
                }
            }.onFailure { wrong += "$name: ${it.message?.lineSequence()?.first()}" }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `Streams plays the one picked, from the search the page already made`() {
        for (title in titles) {
            val pick: ComposeUiTest.() -> Unit = {
                waitUntil(timeoutMillis = WAIT_MS) { onAllNodesWithContentDescription("Streams").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithContentDescription("Streams").performClick()
                waitUntil(timeoutMillis = WAIT_MS) { onAllNodesWithText("goodhash", substring = true).fetchSemanticsNodes().isNotEmpty() }
                onAllNodesWithText("goodhash", substring = true).onFirst().performClick()
            }
            rig(title, Phase.Buffering, autoPlay = false, press = pick) { rig ->
                assertTrue("goodhash" in rig.stub.requestBodies.getValue(RESOLVE), "${title.name}: played another")
                assertEquals(1, rig.searches.get(), "${title.name}: searched again")
            }
        }
    }

    @Test
    fun `the caching screen stays up until the copy is ready or called off`() {
        for (title in titles) for (autoPlay in title.continues) rig(title, Phase.Caching, autoPlay) { rig ->
            waitForIdle()
            assertTrue(rig.gps.isPreparing && rig.gps.isFullscreen, "${title.name}: caching went out of sight")
        }
    }

    @Test
    fun `Play after giving up on a stream that never played goes to another one`() {
        for (title in titles) for (phase in Phase.entries) rig(title, phase, autoPlay = false) { rig ->
            chooseAnother()
            rig.dead.countDown()
            runOnIdle { rig.gps.streamPicker = null }
            rig.stub.requestBodies.remove(RESOLVE)
            resume()
            waitUntil(timeoutMillis = WAIT_MS) { rig.stub.requestBodies.containsKey(RESOLVE) }
            assertTrue("goodhash" in rig.stub.requestBodies.getValue(RESOLVE), "${title.name}, $phase: went back to the dead stream")
        }
    }
}
