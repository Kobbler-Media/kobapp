package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class MyRatingTest {

    private class Case(val page: Destination, val ratingPath: String, val routes: Map<String, (HttpExchange) -> String>, val inMore: Boolean = false)

    private val cases = listOf(
        Case(
            Destination.MovieDetail("m1"), "/api/v1/admin/movies/m1/watch-state",
            mapOf("/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Raw","is_in_library":true}""" }),
        ),
        Case(
            Destination.BookDetail("b1"), "/api/v1/admin/books/b1/reading",
            mapOf("/api/v1/library/books/b1" to { _ -> """{"id":"b1","title":"Thud!","authors":[],"formats":["epub"],"is_in_library":true}""" }),
            inMore = true,
        ),
        Case(Destination.TvShowDetail("show-1"), "$SHOW_PATH/rating", mapOf(SHOW_PATH to { _ -> showJson() })),
        Case(
            Destination.EpisodeDetail("e1-2"), "/api/v1/admin/tv/episodes/e1-2/watch-state",
            mapOf(
                SHOW_PATH to { _ -> showJson() },
                "/api/v1/admin/tv/episodes/e1-2" to { _ -> """{"id":"e1-2","season_id":"season-1","episode_identifier":"2","episode_sort_order":2}""" },
                "/api/v1/admin/tv/seasons/season-1" to { _ -> """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""" },
            ),
        ),
    )

    private fun ComposeUiTest.awaitStars(case: Case, stars: String) {
        if (case.inMore) {
            waitUntil("${case.page}: More", UiTimeoutMs) { rowHas("More") }
            openOverflowIfAny()
        }
        waitUntil("${case.page}: $stars", UiTimeoutMs) { rowHas(stars) }
    }

    private fun ComposeUiTest.openRating(case: Case, stars: String) {
        awaitStars(case, stars)
        onAllNodes(hasContentDescription(stars) or hasText(stars)).onFirst().performClick()
        waitForIdle()
    }

    @Test
    fun `stars given before show, and new ones are saved`() {
        for (case in cases) detailPage(
            case.page, case.routes + (case.ratingPath to { _ -> """{"rating":3}""" }),
            formFactor = FormFactor.Desktop, width = 1700, height = 1000,
        ) { stub ->
            openRating(case, "You gave it 3 of 5")
            onNodeWithContentDescription("5 stars").performClick()
            waitUntil("${case.page}: saved", UiTimeoutMs) { stub.requestBodies[case.ratingPath] == """{"rating":5}""" }
            awaitStars(case, "You gave it 5 of 5")
        }
    }

    @Test
    fun `clearing takes the stars away`() {
        for (case in cases) {
            val methods = CopyOnWriteArrayList<String>()
            detailPage(
                case.page, case.routes + (case.ratingPath to { ex -> methods += ex.requestMethod; """{"rating":3}""" }),
                formFactor = FormFactor.Desktop, width = 1700, height = 1000,
            ) {
                openRating(case, "You gave it 3 of 5")
                onNodeWithText("Clear rating").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { methods.any { it != "GET" } }
                assertEquals(if (case.page is Destination.TvShowDetail) "DELETE" else "PUT", methods.last { it != "GET" })
                assertFalse(rowHas("You gave it 3 of 5"))
                performAction("Rate")
                onNodeWithContentDescription("5 stars").assertExists()
            }
        }
    }
}
