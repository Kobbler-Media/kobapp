package dev.kobbler.app.ui.detail

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.tvshow.StillTag
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The main button says whether the picture comes from the library or the internet. */
@OptIn(ExperimentalTestApi::class)
class PlaySourceTest {

    private val labels = listOf("Play", "Resume", "Stream", "Watch again", "Stream again")

    private fun DesktopComposeUiTest.offered() = labels.filter { onAllNodes(hasText(it) and !hasTestTag(StillTag)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `a movie says where it plays from`() {
        val film = Movie(id = "m1", title = "Film", year = 2020, posterUrl = "", runtimeMinutes = 100)
        for ((movie, expected) in listOf(
            film.copy(filePath = "/f.mkv") to "Play",
            film.copy(filePath = "/f.mkv", watchPositionSeconds = 1_200) to "Resume",
            film.copy(filePath = "/f.mkv", isWatched = true) to "Watch again",
            film to "Stream",
            film.copy(watchPositionSeconds = 1_200) to "Resume",
            film.copy(isWatched = true) to "Stream again",
        )) runUiTest(width = 1280, height = 900) {
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    MovieDetailScreen(
                        movie = movie, api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), formFactor = FormFactor.Desktop,
                        onBack = {}, onPlay = {}, onStream = {}, onWatchedChanged = {},
                    )
                }
            }
            waitForIdle()
            assertEquals(listOf(expected), offered())
        }
    }

    private fun SemanticsNode.says(text: String): Boolean =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || children.any { it.says(text) }

    private fun show(vararg episodes: Episode, position: Int = 0) = TvShow(
        id = "s1", title = "Show", year = 2020, posterUrl = "", seasons = listOf(Season(1, episodes.toList())),
        continueEpisode = ContinueEpisode(0, 0, episodes.first().id!!, position),
    )

    private fun showPage(show: TvShow, test: DesktopComposeUiTest.(List<String>) -> Unit) = runUiTest(width = 1280, height = 900) {
        val wants = CopyOnWriteArrayList<String>()
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/tv/episodes/e1/want" to { _ -> wants += "want"; "{}" },
            // The bulk route, since only it stops the show's auto-want from asking again.
            "/api/v1/admin/tv/episodes/bulk" to { _ -> wants += "unwant"; """{"episodes_affected":1,"auto_want_disabled":true}""" },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token").also { it.canStream = true }
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    TvShowDetailScreen(
                        show = show, formFactor = FormFactor.Desktop, onBack = {}, onPlayEpisode = { _, _, _ -> },
                        onStreamEpisode = { _, _ -> }, api = api,
                    )
                }
            }
            waitForIdle()
            test(wants)
            if ("unwant" in wants) assertTrue(""""action":"unwant"""" in stub.requestBodies.getValue("/api/v1/admin/tv/episodes/bulk"))
        }
    }

    @Test
    fun `a show says where its next episode plays from, and rows mark the ones that stream`() {
        val here = Episode(id = "e1", number = 1, title = "One", filePath = "/e1.mkv", runtimeMinutes = 50)
        val away = here.copy(filePath = null)
        for ((page, expected) in listOf(
            show(here) to "Play",
            show(here, position = 600) to "Resume",
            show(away) to "Stream",
            show(away, position = 600) to "Resume",
        )) showPage(page) {
            assertEquals(listOf(expected), offered())
            val marks = onAllNodesWithTag(StillTag, useUnmergedTree = true).fetchSemanticsNodes().count { it.says("Stream") }
            assertEquals(if (page.seasons[0].episodes[0].filePath == null) 1 else 0, marks, expected)
        }
    }

    @Test
    fun `a row's menu wants the episode and stops wanting it`() {
        val away = Episode(id = "e1", number = 1, title = "One")
        showPage(show(away)) { wants ->
            pickFromEpisode(1, "Want this episode")
            waitUntil("wanted", UiTimeoutMs) { wants == listOf("want") }
            pickFromEpisode(1, "Stop looking for it")
            waitUntil("no longer wanted", UiTimeoutMs) { wants == listOf("want", "unwant") }
            waitUntil("said auto-want is off", UiTimeoutMs) { onAllNodesWithText("Auto-want is now off", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithContentDescription("Episode 1 options").performClick()
            onNodeWithText("Want this episode").assertExists()
        }
        showPage(show(away.copy(wantStatus = "wanted"))) { wants ->
            pickFromEpisode(1, "Stop looking for it")
            waitUntil("no longer wanted", UiTimeoutMs) { wants == listOf("unwant") }
        }
    }
}
