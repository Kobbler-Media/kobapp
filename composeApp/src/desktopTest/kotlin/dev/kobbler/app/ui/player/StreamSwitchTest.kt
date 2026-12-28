package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LOCAL = "/api/v1/admin/stream/local"
private const val SEARCH = "/api/v1/admin/stream/search"
private const val RESOLVE = "/api/v1/admin/stream/resolve"

private val movie = Movie(
    id = "m1", title = "Movie", year = 2020, posterUrl = "",
    filePath = null, runtimeMinutes = 100, watchPositionSeconds = 600,
)

private val show = TvShow(
    id = "show-1", title = "Show", year = 2020, posterUrl = "",
    seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = null)))),
)

private val twoEpisodes = show.copy(
    seasons = listOf(Season(number = 1, episodes = listOf(
        Episode(id = "ep-1", number = 1, title = "One", filePath = null),
        Episode(id = "ep-2", number = 2, title = "Two", filePath = null),
    ))),
)

private val startedShow = show.copy(
    continueEpisode = ContinueEpisode(seasonIdx = 0, episodeIdx = 0, episodeId = "ep-1", positionSeconds = 600),
)

private fun option(hash: String) = """{"id":"$hash","release_title":"Release.$hash","debrid_provider":"realdebrid",
    "debrid_provider_id":"p1","release_key":"$hash","cached":true,"availability":"ready"}"""

private fun routes(resolving: CountDownLatch = CountDownLatch(0)) = routes { resolving }

private fun routes(resolving: () -> CountDownLatch) = mapOf<String, (HttpExchange) -> String>(
    LOCAL to { option("localhash") },
    SEARCH to { """{"options":[${option("searchhash")}],"errors":[]}""" },
    RESOLVE to {
        resolving().await(10, TimeUnit.SECONDS)
        """{"session_id":"sess-1","method":"DirectPlay","direct_url":"/api/v1/admin/stream/sess-1/play",
            "duration_seconds":6000,"subtitles":[],"audio_tracks":[]}"""
    },
    "/api/v1/admin/movies/m1/watch-state" to { """{"watched":false,"position_seconds":600}""" },
    "/api/v1/admin/tv/episodes/ep-1/watch-state" to { """{"watched":false,"position_seconds":600}""" },
)

/**
 * The picker used to belong to the detail screen, which sits under the player: switching
 * from the player drew it out of sight, and with a release played from disk it had never
 * searched, so it came up empty.
 */
@OptIn(ExperimentalTestApi::class)
class StreamSwitchTest {

    private fun ComposeUiTest.switchesFromThePlayer(
        mediaId: String,
        screen: (KobblerApi, GlobalPlayerState) -> @androidx.compose.runtime.Composable () -> Unit,
    ) = StubServer(routes()).use { stub ->
        val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
        val gps = GlobalPlayerState()
        setContent {
            Box {
                screen(api, gps)()
                StreamPickerHost(gps, api)
            }
        }
        waitForIdle()
        onNodeWithContentDescription("From start").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == mediaId && gps.isFullscreen }

        runOnIdle { gps.onSwitchStream!!() }
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.streamPicker?.result?.options?.isNotEmpty() == true }
        onNodeWithText("Stream options").assertExists()
        onNodeWithText("Release.searchhash").performClick()

        waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies[RESOLVE]?.contains("searchhash") == true }
        assertNull(gps.streamPicker)
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == mediaId && gps.isFullscreen }
    }

    @Test
    fun anEpisodeSwitchedFromThePlayerListsReleasesAndPlaysThePick() = runUiTest {
        switchesFromThePlayer("ep-1") { api, gps ->
            {
                InlineTvPlayer(
                    show = startedShow, api = api, formFactor = FormFactor.TV,
                    player = FakePlayer().also { it.durationMs.value = 3_000_000 }, gps = gps, onBack = {},
                )
            }
        }
    }

    @Test
    fun aMovieSwitchedFromThePlayerListsReleasesAndPlaysThePick() = runUiTest {
        switchesFromThePlayer("m1") { api, gps ->
            {
                InlineMoviePlayer(
                    movie = movie, api = api, formFactor = FormFactor.TV,
                    player = FakePlayer().also { it.durationMs.value = 6_000_000 }, gps = gps, onBack = {},
                )
            }
        }
    }

    /** Stopping cleared the switch for good: a title played again from the same screen had no way to change release. */
    private fun ComposeUiTest.keepsTheSwitchAcrossAStop(
        mediaId: String,
        screen: (KobblerApi, GlobalPlayerState, FakePlayer) -> @androidx.compose.runtime.Composable () -> Unit,
    ) = StubServer(routes()).use { stub ->
        val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
        val gps = GlobalPlayerState()
        val player = FakePlayer().also { it.durationMs.value = 3_000_000 }
        setContent { screen(api, gps, player)() }
        waitForIdle()
        onNodeWithContentDescription("From start").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == mediaId && gps.isFullscreen }

        runOnIdle { gps.stop(player, api, gps.teardownScope) }
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == null }
        onNodeWithContentDescription("From start").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == mediaId && gps.isFullscreen }
        waitForIdle()

        assertTrue(gps.isDebrid && gps.onSwitchStream != null, "no way to switch release on the second play")
    }

    @Test
    fun anEpisodePlayedAgainAfterAStopCanStillSwitchRelease() = runUiTest {
        keepsTheSwitchAcrossAStop("ep-1") { api, gps, player ->
            { InlineTvPlayer(show = startedShow, api = api, formFactor = FormFactor.TV, player = player, gps = gps, onBack = {}) }
        }
    }

    @Test
    fun aMoviePlayedAgainAfterAStopCanStillSwitchRelease() = runUiTest {
        keepsTheSwitchAcrossAStop("m1") { api, gps, player ->
            { InlineMoviePlayer(movie = movie, api = api, formFactor = FormFactor.TV, player = player, gps = gps, onBack = {}) }
        }
    }

    @Test
    fun aReleasePickedFromTheEpisodeListOpensThePlayerWhileItResolves() = runUiTest {
        val resolving = CountDownLatch(1)
        StubServer(routes(resolving)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
            val gps = GlobalPlayerState()
            setContent {
                Box {
                    InlineTvPlayer(
                        show = show, api = api, formFactor = FormFactor.TV,
                        player = FakePlayer().also { it.durationMs.value = 3_000_000 }, gps = gps, onBack = {},
                    )
                    StreamPickerHost(gps, api)
                }
            }
            waitForIdle()
            onAllNodesWithContentDescription("Stream options").onFirst().performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { gps.streamPicker?.result?.options?.isNotEmpty() == true }
            onNodeWithText("Release.searchhash").performClick()

            waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies.containsKey(RESOLVE) }
            assertTrue(gps.isPreparing && gps.isFullscreen, "nothing on screen while the pick resolves")
            assertEquals("Show", gps.title)
            resolving.countDown()
            waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == "ep-1" }
        }
    }

    private class Switching(val gps: GlobalPlayerState, val player: FakePlayer, val api: KobblerApi, val resolved: CountDownLatch)

    /** Plays a title, then picks another release whose resolve does not answer until [Switching.resolved]. */
    private fun ComposeUiTest.whileAPickResolves(
        mediaId: String,
        pausedFirst: Boolean = false,
        openPicker: ComposeUiTest.(GlobalPlayerState) -> Unit = { gps -> runOnIdle { gps.onSwitchStream!!() } },
        screen: (KobblerApi, GlobalPlayerState, FakePlayer) -> @androidx.compose.runtime.Composable () -> Unit,
        check: ComposeUiTest.(Switching) -> Unit,
    ) {
        val gate = AtomicReference(CountDownLatch(0))
        StubServer(routes { gate.get() }).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token").apply { canStream = true }
            val gps = GlobalPlayerState()
            val player = FakePlayer().also { it.durationMs.value = 6_000_000 }
            setContent {
                Box {
                    screen(api, gps, player)()
                    StreamPickerHost(gps, api)
                }
            }
            waitForIdle()
            onNodeWithContentDescription("From start").performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == mediaId && player.isPlaying.value && !gps.isStarting }
            if (pausedFirst) runOnIdle { player.pause() }

            val resolved = CountDownLatch(1).also(gate::set)
            openPicker(gps)
            waitUntil(timeoutMillis = UiTimeoutMs) { gps.streamPicker?.result?.options?.isNotEmpty() == true }
            onNodeWithText("Release.searchhash").performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies[RESOLVE]?.contains("searchhash") == true }
            try {
                check(Switching(gps, player, api, resolved))
            } finally {
                resolved.countDown()
            }
        }
    }

    private fun ComposeUiTest.showsTheSwitchAtOnce(
        mediaId: String,
        pausedFirst: Boolean,
        screen: (KobblerApi, GlobalPlayerState, FakePlayer) -> @androidx.compose.runtime.Composable () -> Unit,
    ) = whileAPickResolves(mediaId, pausedFirst, screen = screen) { switching ->
        val (gps, player) = switching.gps to switching.player
        assertTrue(gps.isPreparing && gps.isFullscreen, "the old picture stays up while the pick resolves")
        assertFalse(player.isPlaying.value, "the old release plays on under the loading screen")
        switching.resolved.countDown()
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.debridPlayback?.playing?.id == "searchhash" && player.isPlaying.value }
        assertFalse(gps.isPreparing)
        assertFalse(gps.viewerPause.paused, "the new release would stay paused if its start were retried")
    }

    private fun episodeScreen(shown: TvShow = startedShow) = { api: KobblerApi, gps: GlobalPlayerState, player: FakePlayer ->
        @androidx.compose.runtime.Composable {
            InlineTvPlayer(show = shown, api = api, formFactor = FormFactor.TV, player = player, gps = gps, onBack = {})
        }
    }

    private val movieScreen = { api: KobblerApi, gps: GlobalPlayerState, player: FakePlayer ->
        @androidx.compose.runtime.Composable {
            InlineMoviePlayer(movie = movie, api = api, formFactor = FormFactor.TV, player = player, gps = gps, onBack = {})
        }
    }

    @Test
    fun switchingAPausedEpisodeShowsLoadingAtOnce() = runUiTest { showsTheSwitchAtOnce("ep-1", pausedFirst = true, episodeScreen()) }

    @Test
    fun switchingAPlayingEpisodeShowsLoadingAtOnce() = runUiTest { showsTheSwitchAtOnce("ep-1", pausedFirst = false, episodeScreen()) }

    @Test
    fun switchingAPausedMovieShowsLoadingAtOnce() = runUiTest { showsTheSwitchAtOnce("m1", pausedFirst = true, movieScreen) }

    @Test
    fun switchingAPlayingMovieShowsLoadingAtOnce() = runUiTest { showsTheSwitchAtOnce("m1", pausedFirst = false, movieScreen) }

    private fun ComposeUiTest.cancellingPutsTheOldReleaseBack(pausedFirst: Boolean) =
        whileAPickResolves("ep-1", pausedFirst, screen = episodeScreen()) { switching ->
            val (gps, player) = switching.gps to switching.player
            runOnIdle { gps.cancelStart(player, switching.api, gps.teardownScope) }
            waitForIdle()
            assertFalse(gps.isPreparing)
            assertTrue(gps.isFullscreen)
            assertEquals("ep-1", gps.mediaId)
            assertEquals(!pausedFirst, player.isPlaying.value)
            assertEquals(pausedFirst, gps.viewerPause.paused)
            switching.resolved.countDown()
            Thread.sleep(300)
            waitForIdle()
            assertEquals("localhash", gps.debridPlayback?.playing?.id, "a called-off switch happened anyway")
        }

    @Test
    fun aSwitchCalledOffResumesWhatWasPlaying() = runUiTest { cancellingPutsTheOldReleaseBack(pausedFirst = false) }

    @Test
    fun aSwitchCalledOffLeavesAPausedEpisodePaused() = runUiTest { cancellingPutsTheOldReleaseBack(pausedFirst = true) }

    @Test
    fun aPickForAnotherEpisodeNamesItWhileItLoads() = runUiTest {
        whileAPickResolves(
            "ep-1",
            openPicker = { onAllNodesWithContentDescription("Stream options")[1].performClick() },
            screen = episodeScreen(twoEpisodes.copy(continueEpisode = startedShow.continueEpisode)),
        ) { switching ->
            val gps = switching.gps
            assertTrue(gps.isPreparing && gps.isFullscreen)
            assertEquals("S1 E2 • Two", gps.subtitle)
            runOnIdle { gps.cancelStart(switching.player, switching.api, gps.teardownScope) }
            assertEquals("S1 E1 • One", gps.subtitle)
        }
    }
}
