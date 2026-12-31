package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertTrue

/** What a library page can be narrowed to and ordered by, on every kind of page. */
@OptIn(ExperimentalTestApi::class)
class LibraryFiltersTest {

    private class Page(val name: String, val wanted: String, val screen: @Composable (KobblerApi, FormFactor) -> Unit)

    private val pages = listOf(
        Page("movies", "wanted=true") { api, form -> MoviesScreen(api = api, formFactor = form, onMovieClick = {}) },
        Page("tv", "wanted=true") { api, form -> TvShowsScreen(api = api, formFactor = form, onShowClick = {}) },
        Page("books", "want_status=active") { api, form ->
            BooksScreen(api = api, audiobooksOnly = false, formFactor = form, onBookClick = {}, onAuthorClick = {}, onSeriesClick = {})
        },
    )

    private fun list(exchange: HttpExchange): String {
        val query = exchange.requestURI.query.orEmpty()
        val titles = when {
            "search=Nope" in query -> emptyList()
            "search=" in query -> listOf("Found One")
            "wanted=true" in query || "want_status=active" in query -> listOf("Wanted One")
            "sort=size_desc" in query -> listOf("Big One")
            else -> listOf("Plain One")
        }
        return titles.joinToString(",", prefix = """{"items":[""", postfix = "]}") { """{"id":"$it","title":"$it","size_bytes":2340000000}""" }
    }

    private fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.awaitText(text: String) = waitUntil(text, UiTimeoutMs) { has(text) }

    private fun each(form: FormFactor, test: DesktopComposeUiTest.(Page) -> Unit) = pages.forEach { page ->
        runUiTest(width = 1280, height = 900) {
            DataCache.clear()
            StubServer(
                mapOf(
                    "/api/v1/admin/movies" to ::list,
                    "/api/v1/admin/tv/shows" to ::list,
                    "/api/v1/library/books" to ::list,
                    "/api/v1/admin/discover" to { _ -> """{"watch_next":[],"recently_added":[],"sections":[]}""" },
                    "/api/v1/admin/dashboard" to { _ -> "{}" },
                ),
            ).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent { KobappTheme(formFactor = form) { FocusScopeHost(id = "browse") { page.screen(api, form) } } }
                awaitText("Plain One")
                test(page)
            }
        }
    }

    private fun DesktopComposeUiTest.find(name: String) {
        onNodeWithText("Find by name").performClick()
        onNode(hasSetTextAction()).performTextInput(name)
        onNodeWithText("Save").performClick()
    }

    @Test
    fun `wanted titles alone`() = each(FormFactor.Desktop) {
        onNodeWithText("Wanted").performClick()
        awaitText("Wanted One")
        assertTrue(!has("Plain One"), it.name)
    }

    @Test
    fun `by size, each card saying its own`() = each(FormFactor.Desktop) {
        onNodeWithText("A to Z").performClick()
        onNodeWithText("Largest").performClick()
        awaitText("Big One")
        assertTrue(has("2.3 GB"), it.name)
    }

    @Test
    fun `by name, and back`() = each(FormFactor.Desktop) {
        find("Found")
        awaitText("Found One")
        onAllNodesWithText("Found").onLast().performClick()
        onNodeWithText("Cancel").performClick()
        assertTrue(has("Found One"), it.name)
    }

    @Test
    fun `a remote can still reach the filters when nothing matches`() = each(FormFactor.TV) { page ->
        find("Nope")
        awaitText("Nothing matches")
        waitUntil("${page.name}: something has focus", UiTimeoutMs) {
            onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
