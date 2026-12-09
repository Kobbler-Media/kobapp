package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import kotlin.test.fail

/**
 * A letter at the end of the list — W in a category of 161 with seven under it — loaded a
 * window of eight. Too short to scroll, it sat at the top of the page, where the grid took
 * itself to be near its start and prepended the page before: the titles picked were pushed
 * a screen down and the viewer was left looking at the header.
 */
@OptIn(ExperimentalTestApi::class)
class BrowseShortTailJumpTest {

    private val titles = List(60) { "Apple%02d".format(it + 1) } + List(7) { "Walrus${it + 1}" }
    private val pageSize = 50

    private fun HttpExchange.param(name: String): String? =
        requestURI.query.orEmpty().split('&').firstOrNull { it.startsWith("$name=") }?.removePrefix("$name=")

    // The server's paging, by position: "n:k" pages forward from k, "p:k" backward to it.
    private fun page(exchange: HttpExchange, item: (String) -> String): String {
        val around = exchange.param("around")
        val cursor = exchange.param("cursor")
        val (from, to) = when {
            around != null -> {
                jumped = true
                val at = titles.indexOf(around)
                val before = (exchange.param("around_before")?.toInt() ?: 0).coerceAtMost(at)
                (at - before) to minOf(titles.size, at - before + pageSize)
            }
            cursor?.startsWith("p:") == true -> cursor.drop(2).toInt().let { maxOf(0, it - pageSize) to it }
            cursor?.startsWith("n:") == true -> cursor.drop(2).toInt().let { it to minOf(titles.size, it + pageSize) }
            else -> 0 to minOf(titles.size, pageSize)
        }
        val prev = if (from > 0) ""","prev_cursor":"p:$from"""" else ""
        val next = if (to < titles.size) ""","next_cursor":"n:$to"""" else ""
        return titles.subList(from, to).joinToString(",", prefix = """{"items":[""", postfix = "]$prev$next}") { item(it) }
    }

    private val first: (HttpExchange) -> String = { _ -> """{"id":"Walrus1","title":"Walrus1"}""" }
    @Volatile private var jumped = false
    private val letters: (HttpExchange) -> String = { _ -> """{"letters":["A","W"]}""" }

    private class Case(val name: String, val screen: @Composable (KobblerApi) -> Unit)

    private val cases = listOf(
        Case("movies") { api -> MoviesScreen(api = api, formFactor = FormFactor.TV, onMovieClick = {}) },
        Case("tv") { api -> TvShowsScreen(api = api, formFactor = FormFactor.TV, onShowClick = {}) },
        Case("books") { api -> BooksScreen(api = api, audiobooksOnly = false, formFactor = FormFactor.TV, onBookClick = {}) },
    )

    private fun DesktopComposeUiTest.shown(text: String) =
        onAllNodesWithText(text).fetchSemanticsNodes().any { node ->
            val bounds = node.boundsInRoot
            bounds.height > 0 && bounds.bottom > 0 && bounds.top < 900
        }

    @Test
    fun aLetterAtTheEndOfTheListLandsOnIt() {
        val lost = mutableListOf<String>()
        for (case in cases) runUiTest(width = 1280, height = 900) {
            DataCache.clear()
            jumped = false
            val video: (HttpExchange) -> String = { ex -> page(ex) { """{"id":"$it","title":"$it","year":2020}""" } }
            StubServer(
                mapOf(
                    "/api/v1/admin/movies" to video,
                    "/api/v1/admin/tv/shows" to video,
                    "/api/v1/library/books" to { ex -> page(ex) { """{"id":"$it","title":"$it","authors":[]}""" } },
                    "/api/v1/admin/movies/available-letters" to letters,
                    "/api/v1/admin/tv/shows/available-letters" to letters,
                    "/api/v1/library/books/available-letters" to letters,
                    "/api/v1/admin/movies/first-by-letter" to first,
                    "/api/v1/admin/tv/shows/first-by-letter" to first,
                    "/api/v1/library/books/first-by-letter" to first,
                    "/api/v1/admin/discover" to { _ -> """{"watch_next":[],"recently_added":[],"sections":[]}""" },
                    "/api/v1/admin/dashboard" to { _ -> "{}" },
                ),
            ).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    KobappTheme(formFactor = FormFactor.TV) {
                        FocusScopeHost(id = "browse") { case.screen(api) }
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("W").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("W").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { jumped }
                // Long enough for the page before to have been fetched and put in.
                repeat(3) { waitForIdle(); Thread.sleep(500) }
                waitForIdle()
                if (!shown("Walrus1")) lost += case.name
            }
        }
        if (lost.isNotEmpty()) fail("the letter picked was scrolled out of view: ${lost.joinToString()}")
    }
}
