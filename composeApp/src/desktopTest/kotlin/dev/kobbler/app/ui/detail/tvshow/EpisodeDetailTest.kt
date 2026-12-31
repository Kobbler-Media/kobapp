package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val EPISODE = "/api/v1/admin/tv/episodes/e1-3"

@OptIn(ExperimentalTestApi::class)
class EpisodeDetailTest {

    private val credits = """{"show_id":"show-1","series_regulars":[{"person_id":"p1","name":"Lead Actor","character":"Hero"}],
        "guest_stars":[{"person_id":"p2","name":"Guest Actor","character":"Villain"}],
        "crew":[{"person_id":"p3","name":"Dee Rector","department":"Directing","job":"Director"},
                {"person_id":"p4","name":"Ray Ter","department":"Writing","job":"Writer"}]}"""

    private fun routes(json: String = showJson()): Map<String, (HttpExchange) -> String> = mapOf(
        SHOW_PATH to { _ -> json },
        EPISODE to { _ -> """{"id":"e1-3","season_id":"season-1","episode_identifier":"3","episode_sort_order":3,"rating":8.4}""" },
        "/api/v1/admin/tv/seasons/season-1" to { _ -> """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""" },
        "$EPISODE/cast" to { _ -> credits },
    )

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.scrollToEpisode() {
        onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("S3E1 title"))
    }

    private fun DesktopComposeUiTest.waitFor(text: String) = waitUntil(text, UiTimeoutMs) { shown(text) }

    @Test
    fun `the page says who made it and steps across seasons`() {
        for (formFactor in FormFactor.entries) {
            val nav = NavigationState()
            detailPage(Destination.EpisodeDetail("e1-3"), routes(), nav = nav, formFactor = formFactor) {
                waitFor("S01 E03 · S1E3 title")
                listOf("Dee Rector", "Ray Ter", "Lead Actor", "Guest Actor", "S01 E02 · S1E2 title").forEach {
                    assertTrue(shown(it), "$formFactor: $it")
                }
                onNodeWithText("S02 E01 · S2E1 title").performScrollTo().performClick()
                waitForIdle()
                assertEquals<Destination>(Destination.EpisodeDetail("e2-1"), nav.current, "$formFactor")
                nav.goBack()
                assertTrue(nav.current !is Destination.EpisodeDetail, "$formFactor: back leaves the episodes")
            }
        }
    }

    @Test
    fun `an episode that is not held can be wanted and streamed from its page`() = detailPage(
        Destination.EpisodeDetail("e1-3"),
        routes(showJson(inLibrary = { _, _ -> false })) + ("$EPISODE/want" to { _ -> "{}" }),
        canStream = true, formFactor = FormFactor.Desktop, width = 1700, height = 1000,
    ) { stub ->
        waitFor("Stream")
        onNodeWithContentDescription("Want").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies["$EPISODE/want"] != null }
        onNodeWithContentDescription("Wanted").assertExists()
    }

    @Test
    fun `nobody looks for streams of an episode that has not aired`() = detailPage(
        Destination.EpisodeDetail("e1-3"),
        routes(showJson(inLibrary = { _, _ -> false }, airs = { _, _ -> "2999-01-01" })), canStream = true,
    ) { stub ->
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Airs", substring = true).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        Thread.sleep(300)
        assertEquals(null, stub.requestBodies["/api/v1/admin/stream/search"])
    }

    @Test
    fun `holding an episode offers its page`() {
        val nav = NavigationState()
        showPage(routes = routes(), nav = nav, formFactor = FormFactor.Desktop) {
            scrollToEpisode()
            onAllNodesWithText("S3E1 title").onFirst().performTouchInput { longClick() }
            onNodeWithText("Episode details").performClick()
            waitForIdle()
            assertEquals<Destination>(Destination.EpisodeDetail("e3-1"), nav.current)
        }
    }

    @Test
    fun `an episode that cannot play opens its page when pressed`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop)) {
            val nav = NavigationState()
            showPage(json = showJson(inLibrary = { _, _ -> false }), nav = nav, formFactor = formFactor) {
                scrollToEpisode()
                onAllNodesWithText("S3E1 title").onFirst().performClick()
                waitForIdle()
                assertEquals<Destination>(Destination.EpisodeDetail("e3-1"), nav.current, "$formFactor")
            }
        }
    }

    @Test
    fun `a phone row gives the title the width beside the picture`() = showPage(
        json = showJson(inLibrary = { _, _ -> false }), canStream = true, formFactor = FormFactor.Phone,
    ) {
        scrollToEpisode()
        val title = onAllNodesWithText("S3E1 title", useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()
        val watched = onAllNodesWithContentDescription("Mark watched").onFirst().getUnclippedBoundsInRoot()
        assertTrue(watched.top >= title.bottom, "buttons at ${watched.top}, title down to ${title.bottom}")
    }

    @Test
    fun `the still keeps its shape and size over the show's backdrop, clear of the buttons`() {
        val page = EpisodePage(
            TvShow(
                id = "s", title = "Remote Show", year = 2015, posterUrl = "", backdropUrl = "http://127.0.0.1:1/b.jpg",
                seasons = listOf(Season(1, listOf(Episode(id = "e1", number = 1, title = "Pilot", thumbnailUrl = "http://127.0.0.1:1/s.jpg")))),
            ),
            0, 0,
        )
        for ((formFactor, width) in listOf(FormFactor.TV to 960, FormFactor.Desktop to 1440, FormFactor.Phone to 412)) runUiTest(width = width, height = 900) {
            setContent {
                KobappTheme(formFactor = formFactor) {
                    EpisodeDetailScreen(page, KobblerApi(HttpClient(), "http://127.0.0.1:1", "t"), formFactor, {}, {}, {}, {})
                }
            }
            waitForIdle()
            val still = onNodeWithTag(EpisodeStillTag).getUnclippedBoundsInRoot()
            assertTrue(still.width <= 380.dp, "$formFactor: ${still.width} wide")
            assertEquals(16f / 9f, still.width / still.height, 0.02f, "$formFactor")
            if (formFactor == FormFactor.Phone) return@runUiTest
            val buttons = onNodeWithContentDescription("Mark watched").getUnclippedBoundsInRoot()
            assertTrue(still.bottom <= buttons.top, "$formFactor: still to ${still.bottom}, buttons from ${buttons.top}")
        }
    }
}
