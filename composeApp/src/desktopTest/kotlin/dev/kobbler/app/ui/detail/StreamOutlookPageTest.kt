package dev.kobbler.app.ui.detail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SEARCH = "/api/v1/admin/stream/search"
private const val OPTION = """{"options":[{"id":"o1","release_title":"Release.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}"""

/** The main button only offers a stream once there is one, on every page that streams. */
@OptIn(ExperimentalTestApi::class)
class StreamOutlookPageTest {
    private class Page(val name: String, val destination: Destination, val routes: Map<String, (HttpExchange) -> String>)

    private val pages = listOf(
        Page(
            "episode", Destination.EpisodeDetail("e1-3"),
            mapOf(
                SHOW_PATH to { _ -> showJson(inLibrary = { _, _ -> false }) },
                "/api/v1/admin/tv/episodes/e1-3" to { _ -> """{"id":"e1-3","season_id":"season-1","episode_identifier":"3","episode_sort_order":3}""" },
                "/api/v1/admin/tv/seasons/season-1" to { _ -> """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""" },
            ),
        ),
        Page(
            "film", Destination.MovieDetail("m1"),
            mapOf("/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Film","year":2020}""" }),
        ),
        Page(
            "discovered film", Destination.DiscoverItemDetail("movie", "tmdb", "7"),
            mapOf("/api/v1/admin/discover/movie/tmdb/7" to { _ -> """{"media_type":"movie","provider":"tmdb","details":{"title":"Film","year":2020}}""" }),
        ),
        Page(
            "discovered show", Destination.DiscoverItemDetail("tv", "tmdb", "8"),
            mapOf(
                "/api/v1/admin/discover/tv/tmdb/8" to { _ ->
                    """{"media_type":"tv","provider":"tmdb","details":{"title":"Show","year":2020,"seasons":[{"season_number":1,"title":"Season 1","episode_count":1}]}}"""
                },
                "/api/v1/admin/discover/tv/tmdb/8/season/1" to { _ -> """{"episodes":[{"episode_number":1,"title":"One"}]}""" },
            ),
        ),
    )

    private fun DesktopComposeUiTest.waitFor(text: String) =
        waitUntil("$text shows", UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `the button waits for the search, then offers what it found`() {
        for (page in pages) for ((answer, label) in listOf(
            OPTION to "Stream",
            """{"options":[],"errors":[]}""" to "No streams yet",
            """{"options":[],"errors":["Indexer down"]}""" to "Stream",
        )) {
            val found = CountDownLatch(1)
            val searches = CopyOnWriteArrayList<String>()
            val search = SEARCH to { _: HttpExchange -> searches += "search"; found.await(20, TimeUnit.SECONDS); answer }
            detailPage(page.destination, page.routes + search, canStream = true, formFactor = FormFactor.TV) {
                waitFor("Finding streams…")
                onNodeWithText("Finding streams…").assertIsNotEnabled()
                waitUntil("focus on the waiting button", UiTimeoutMs) { focusedText() == "Finding streams…" }
                found.countDown()
                val lead = awaitLead(label)
                waitForIdle()
                val none = label != "Stream"
                assertEquals(none, lead.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Disabled) != null, "${page.name}: $label")
                assertEquals(if (none) 0 else 1, onAllNodesWithContentDescription(ChooseStreamLabel).fetchSemanticsNodes().size, "${page.name}: Streams beside $label")
                assertEquals(label, focusedText()?.substringBefore(" S1"), "${page.name}: focus moved")
                assertEquals(1, searches.size, "${page.name}: searched more than once")
            }
        }
    }
}
