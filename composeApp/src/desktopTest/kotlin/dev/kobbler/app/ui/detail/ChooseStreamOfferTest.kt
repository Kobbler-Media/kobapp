package dev.kobbler.app.ui.detail

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.player.GlobalPlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val SEARCH = "/api/v1/admin/stream/search"

/** A title with a file plays that: only one that would be streamed has streams to choose from. */
@OptIn(ExperimentalTestApi::class)
class ChooseStreamOfferTest {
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
    fun `a title with a file has no list of streams, on the row or in More`() {
        for ((name, destination, routes) in pages) for (formFactor in listOf(FormFactor.Desktop, FormFactor.Phone)) {
            detailPage(destination, routes, canStream = true, formFactor = formFactor, width = 1200, height = 900) {
                waitUntil("$name, $formFactor: More", UiTimeoutMs) { onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty() }
                assertFalse(rowHas(ChooseStreamLabel), "$name, $formFactor: on the row")
                openOverflowIfAny()
                assertFalse(rowHas(ChooseStreamLabel), "$name, $formFactor: in More")
            }
        }
    }

    @Test
    fun `the edge of Stream opens the list, by touch and by remote`() {
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Film","year":2020}""" },
            SEARCH to { _ -> """{"options":[{"id":"o1","release_title":"Release.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}""" },
        )
        for (formFactor in FormFactor.entries) {
            val gps = GlobalPlayerState()
            detailPage(Destination.MovieDetail("m1"), routes, canStream = true, gps = gps, formFactor = formFactor, width = 1200, height = 900) {
                waitUntil("$formFactor: the edge", UiTimeoutMs) { rowHas(ChooseStreamLabel) }
                if (formFactor == FormFactor.TV) {
                    waitUntil("focus on Stream", UiTimeoutMs) { focusedText() == "Stream" }
                    press(Key.DirectionRight)
                    assertEquals(ChooseStreamLabel, focusedText())
                    press(Key.Enter)
                } else {
                    onNodeWithContentDescription(ChooseStreamLabel).performClick()
                }
                waitUntil("$formFactor: the list opens", UiTimeoutMs) { gps.streamPicker != null }
            }
        }
    }
}
