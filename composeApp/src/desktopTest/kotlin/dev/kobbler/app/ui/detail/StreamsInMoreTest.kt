package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.player.GlobalPlayerState
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SEARCH = "/api/v1/admin/stream/search"

/** A title with a file plays that; choosing a stream instead is a rarer wish, kept in More. */
@OptIn(ExperimentalTestApi::class)
class StreamsInMoreTest {
    private val pages = listOf<Triple<String, Destination, Map<String, (HttpExchange) -> String>>>(
        Triple("film", Destination.MovieDetail("m1"), mapOf("/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Film","year":2020,"is_in_library":true}""" })),
        Triple("show", Destination.TvShowDetail("show-1"), mapOf(SHOW_PATH to { _ -> showJson() })),
        Triple(
            "episode", Destination.EpisodeDetail("e1-3"),
            mapOf(
                SHOW_PATH to { _ -> showJson() },
                "/api/v1/admin/tv/episodes/e1-3" to { _ -> """{"id":"e1-3","season_id":"season-1","episode_identifier":"3","episode_sort_order":3}""" },
                "/api/v1/admin/tv/seasons/season-1" to { _ -> """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""" },
            ),
        ),
    )

    @Test
    fun `a title with a file offers its streams from More`() {
        val search = SEARCH to { _: HttpExchange ->
            """{"options":[{"id":"o1","release_title":"Release.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}"""
        }
        for ((name, destination, routes) in pages) for (formFactor in listOf(FormFactor.Desktop, FormFactor.Phone)) {
            val gps = GlobalPlayerState()
            detailPage(destination, routes + search, canStream = true, gps = gps, formFactor = formFactor, width = 1200, height = 900) { stub ->
                waitUntil("$name, $formFactor: More", UiTimeoutMs) { onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(0, onAllNodesWithContentDescription("Streams").fetchSemanticsNodes().size, "$name, $formFactor: on the row")
                openOverflowIfAny()
                assertEquals(1, onAllNodesWithText("Streams").fetchSemanticsNodes().size, "$name, $formFactor: in More")
                performAction("Streams")
                waitUntil("$name, $formFactor: the list opens", UiTimeoutMs) { gps.streamPicker != null && SEARCH in stub.requestBodies }
            }
        }
    }
}
