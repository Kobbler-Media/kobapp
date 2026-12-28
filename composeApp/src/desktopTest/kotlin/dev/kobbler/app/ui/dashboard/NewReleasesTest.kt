package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.home.releasedLabel
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalTestApi::class)
class NewReleasesTest {

    private val asked = CopyOnWriteArrayList<Map<String, String>>()

    private fun title(id: Int, name: String = "Fresh $id") =
        """{"provider":"tmdb","provider_id":"$id","media_type":"movie","title":"$name","release_date":"2020-12-22","rating":7.14}"""

    private val home =
        """{"watch_next":[],"recently_added":[],"sections":[""" +
            """{"title":"New Releases","section_key":"new_releases","sort_order":0,"items":[${title(1)}]},""" +
            """{"title":"Trending","section_key":"trending_movies","sort_order":1,"items":[${title(2, "Trendy")}]}]}"""

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover" to { _ -> home },
        "/api/v1/admin/discover/new/filters" to { _ -> """{"genres":["Comedy","Horror"],"services":[{"id":8,"name":"Netflix"}]}""" },
        "/api/v1/admin/discover/new" to { ex ->
            val query = ex.requestURI.rawQuery.orEmpty().split("&").filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }
            asked += query
            when {
                query["genre"] == "Horror" -> """{"items":[${title(900, "Scary")}],"next_cursor":null}"""
                "cursor" in query -> """{"items":[${(40..60).joinToString(",") { title(it) }}],"next_cursor":null}"""
                else -> """{"items":[${(1..40).joinToString(",") { title(it) }}],"next_cursor":"40.-"}"""
            }
        },
        "/api/v1/admin/discover/movie/tmdb/1" to { _ -> """{"media_type":"movie","provider":"tmdb","details":{"title":"Fresh 1"}}""" },
    )

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun DesktopComposeUiTest.await(text: String) = waitUntil(text, UiTimeoutMs) { shown(text) }

    private fun app(formFactor: FormFactor, width: Int = 1280, test: DesktopComposeUiTest.(NavigationState) -> Unit) = runUiTest(width = width, height = 900) {
        DataCache.clear()
        asked.clear()
        StubServer(routes).use { stub ->
            val nav = NavigationState()
            val api = KobblerApi(HttpClient(), stub.url, "token")
            setContent {
                val auth = AuthState(rememberCoroutineScope(), formFactor)
                CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                    KobappTheme(formFactor = formFactor) {
                        DesktopScaffold(nav = nav, navConfig = defaultNavConfig, api = api, formFactor = formFactor, player = null, gps = GlobalPlayerState())
                    }
                }
            }
            test(nav)
        }
    }

    @Test
    fun `only the new releases row ends in see all`() {
        for (formFactor in FormFactor.entries) runUiTest(width = 1280, height = 1400) {
            DataCache.clear()
            StubServer(routes).use { stub ->
                var opened = 0
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        HomeScreen(KobblerApi(HttpClient(), stub.url, "token"), formFactor, onNewReleasesClick = { opened++ })
                    }
                }
                await("Trendy")
                assertTrue(shown("Dec 22, 2020 · 7.1"), "$formFactor: the card says when it came out")
                onNodeWithText("See all").performClick()
                waitForIdle()
                assertEquals(1, opened, "$formFactor")
            }
        }
    }

    @Test
    fun `choices narrow the list and are asked of the server`() = app(FormFactor.Desktop) { nav ->
        nav.openNewReleases()
        await("Fresh 1")
        assertEquals(mapOf("sort" to "newest", "days" to "90", "min_votes" to "10"), asked.first())

        for ((chip, choice) in listOf("Genre" to "Horror", "Any score" to "7+", "Any service" to "Netflix", "Past 3 months" to "Past year", "Newest" to "Highest rated")) {
            await(chip)
            onNodeWithText(chip).performClick()
            await(choice)
            onNodeWithText(choice).performClick()
            waitForIdle()
        }
        onNode(hasText("Movies") and hasAnySibling(hasText("All"))).performClick()
        waitUntil("the last question", UiTimeoutMs) { asked.last()["type"] == "movie" }
        assertEquals(
            mapOf("type" to "movie", "sort" to "rating", "days" to "365", "min_votes" to "10", "min_score" to "7", "genre" to "Horror", "service" to "8"),
            asked.last(),
        )
        await("Scary")
        assertTrue(!shown("Fresh 1"))
    }

    @Test
    fun `a phone keeps its filters on one line that scrolls`() = app(FormFactor.Phone, width = 412) { nav ->
        nav.openNewReleases()
        await("Fresh 1")
        val tops = listOf("Genre", "Past 3 months", "Any score", "10+ votes", "Any service", "Newest").map { onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(1, tops.toSet().size, "the filters start at $tops")
        onNodeWithText("Newest").performScrollTo().assertIsDisplayed().performClick()
        await("Highest rated")
    }

    @Test
    fun `scrolling on brings the next page and no title twice`() = app(FormFactor.Desktop) { nav ->
        nav.openNewReleases()
        await("Fresh 1")
        val grid = onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Fresh ", substring = true)))
        grid.performScrollToIndex(39)
        waitUntil("sixty titles, 40 not repeated", UiTimeoutMs) { runCatching { grid.performScrollToIndex(59) }.isSuccess }
        assertEquals("40.-", asked.last()["cursor"])
        await("Fresh 60")
    }

    @Test
    fun `back from a title returns to it without asking again`() = app(FormFactor.TV) { nav ->
        nav.openNewReleases()
        await("Fresh 1")
        onNodeWithText("Fresh 1").requestFocus()
        waitForIdle()
        press(Key.Enter)
        waitUntil("the title's page", UiTimeoutMs) { nav.current is Destination.DiscoverItemDetail }
        val before = asked.size
        press(Key.Back)
        waitUntil("focus on the title", UiTimeoutMs) {
            nav.current == Destination.NewReleases && onAllNodes(isFocused() and hasText("Fresh 1")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(before, asked.size)
    }

    @Test
    fun `a release is dated by how long ago it was`() {
        val today = LocalDate(2026, 12, 25)
        val labels = listOf(LocalDate(2026, 12, 25), LocalDate(2026, 12, 24), LocalDate(2026, 10, 6), LocalDate(2025, 12, 26)).map { releasedLabel(it, today) }
        assertEquals(listOf("Today", "Yesterday", "Oct 6", "Dec 26, 2025"), labels)
    }

    private fun DesktopComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(400)
        waitForIdle()
    }
}
