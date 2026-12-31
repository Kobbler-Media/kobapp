package dev.kobbler.app.ui.player

import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.runUiTest
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.offline.OfflineHooks
import dev.kobbler.app.platform.FormFactor
import io.ktor.client.HttpClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * With no server, a downloaded episode that ends must not try to open the next one it
 * cannot reach: autoplay stops as it does at the end of a show, and only a skip the viewer
 * asked for says why it went nowhere.
 */
@OptIn(ExperimentalTestApi::class)
class OfflineNextEpisodeTest {

    private val show = TvShow(
        id = "show-1", title = "Show", year = 2020, posterUrl = "",
        seasons = listOf(
            Season(
                number = 1,
                episodes = listOf(
                    Episode(id = "ep-1", number = 1, title = "One", filePath = "one.mkv"),
                    Episode(id = "ep-2", number = 2, title = "Two", filePath = "two.mkv"),
                ),
            ),
        ),
        continueEpisode = ContinueEpisode(seasonIdx = 0, episodeIdx = 0, episodeId = "ep-1"),
    )

    private class OnlyEpisodeOneDownloaded(override val isOffline: Boolean = true) : OfflineHooks {
        override fun cachedResponse(path: String): String? = null
        override suspend fun onResponse(path: String, body: String) {}
        override fun onNetworkFailure() {}
        override fun queueWrite(owner: String, method: String, path: String, body: String) = isOffline && !path.endsWith("/playback/sessions")
        override fun onWrite(path: String, body: String) {}
        override fun pendingResumeSeconds(owner: String, watchStatePath: String): Int? = 0
        override fun pendingWriteBody(owner: String, path: String): String? = null
        override suspend fun playbackSession(
            mediaType: String,
            mediaId: String,
            mint: suspend () -> KobblerApi.StreamSession?,
        ) = if (mediaId == "ep-1") KobblerApi.StreamSession(url = "http://127.0.0.1:1/o/ep-1", sessionId = "offline:ep-1", method = "direct_play", durationSeconds = 3600.0) else null
        override fun audioUrl(bookId: String, fileId: String): String? = null
        override fun bookFilePath(bookId: String, formats: List<String>): String? = null
        override fun servesLocally(url: String) = url.startsWith("http://127.0.0.1:1/o/")
        override fun isLocalSession(sessionId: String) = sessionId.startsWith("offline:")
    }

    private fun episodeOneEnds(end: GlobalPlayerState.() -> Unit, check: (GlobalPlayerState) -> Unit) = runUiTest {
        val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token", offline = OnlyEpisodeOneDownloaded())
        val player = FakePlayer().also { it.durationMs.value = 3_600_000 }
        val gps = GlobalPlayerState()
        setContent {
            InlineTvPlayer(show = show, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, autoPlay = true, onBack = {})
        }
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == "ep-1" }
        runOnIdle { gps.end() }
        waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId != "ep-1" || gps.loadingError != null }
        waitForIdle()
        check(gps)
    }

    @Test
    fun `a saved copy of an episode the library does not hold plays from the device, whichever page it is pressed on`() {
        val streamed = show.copy(seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "ep-1", number = 1, title = "One", filePath = null, watchProgress = 0.1f)))), continueEpisode = show.continueEpisode?.copy(positionSeconds = 600))
        val pages = listOf<@Composable (KobblerApi, FakePlayer, GlobalPlayerState) -> Unit>(
            { api, player, gps -> InlineTvPlayer(show = streamed, api = api, formFactor = FormFactor.Phone, player = player, gps = gps, onBack = {}) },
            { api, player, gps ->
                InlineEpisodePlayer(EpisodePage(streamed, 0, 0), api, FormFactor.Phone, player, gps, onBack = {}, onOpenShow = {}, onOpenEpisode = {})
            },
        )
        for (page in pages) runUiTest {
            val option = """{"options":[{"id":"o1","release_title":"Release","debrid_provider":"rd","debrid_provider_id":"rd1"}]}"""
            StubServer(mapOf("/api/v1/admin/stream/search" to { option })).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token", offline = OnlyEpisodeOneDownloaded(isOffline = false)).apply { canStream = true }
                val gps = GlobalPlayerState()
                setContent { page(api, FakePlayer().also { it.durationMs.value = 3_600_000 }, gps) }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Resume").fetchSemanticsNodes().isNotEmpty() }
                mainClock.advanceTimeBy(1_000)
                Thread.sleep(300)
                onNodeWithText("Resume").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == "ep-1" || gps.loadingError != null || stub.requestBodies.containsKey("/api/v1/admin/stream/resolve") }
                assertEquals("offline:ep-1", gps.sessionId)
            }
        }
    }

    @Test
    fun `autoplay past a downloaded episode stops without an error`() =
        episodeOneEnds({ assertNotNull(onFinished, "no autoplay handler")() }) { gps ->
            assertNull(gps.loadingError, "autoplay raised: ${gps.loadingError}")
            assertEquals(null, gps.mediaId)
        }

    @Test
    fun `skipping to an episode that is not downloaded says the server cannot be reached`() =
        episodeOneEnds({ assertNotNull(onSkipNext, "no skip-next handler")() }) { gps ->
            assertTrue(gps.loadingError?.contains("Can't reach the server") == true, "skip said: ${gps.loadingError}")
        }
}
