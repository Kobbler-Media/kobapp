package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/** A next page that takes its time and starts with a row already listed. */
@OptIn(ExperimentalTestApi::class)
class LibraryPagingTest {

    private class Case(val path: String, val content: @Composable (KobblerApi) -> Unit)

    private val desktop = FormFactor.Desktop

    private val cases = listOf(
        Case("/api/v1/admin/movies") { MoviesScreen(api = it, formFactor = desktop, onMovieClick = {}) },
        Case("/api/v1/admin/tv/shows") { TvShowsScreen(api = it, formFactor = desktop, onShowClick = {}) },
        Case("/api/v1/library/books") { BooksScreen(api = it, audiobooksOnly = false, formFactor = desktop, onBookClick = {}, onAuthorClick = {}, onSeriesClick = {}) },
        Case("/api/v1/admin/watch-history") { WatchHistoryScreen(api = it, onBack = {}) },
    )

    @Test
    fun `the next page is asked for once and its repeats are left out`() {
        val failures = cases.mapNotNull { case ->
            runCatching { check(case) }.exceptionOrNull()?.let { "${case.path}: ${it.message?.lineSequence()?.first()}" }
        }
        assertEquals(emptyList(), failures)
    }

    private fun page(rows: IntRange, next: String?) = rows.joinToString(
        ",", """{"items":[""", """],"next_cursor":${next?.let { "\"$it\"" }},"total_count":79,"total":80}""",
    ) { """{"id":"r$it","media_type":"movie","tmdb_id":$it,"title":"Title $it","year":2020,"authors":[]}""" }

    private fun check(case: Case) = runUiTest(width = 1280, height = 800) {
        DataCache.clear()
        val later = AtomicInteger()
        StubServer(
            mapOf(
                case.path to { exchange ->
                    val query = exchange.requestURI.query.orEmpty()
                    if ("cursor=more" in query || "offset=40" in query) {
                        later.incrementAndGet()
                        Thread.sleep(300)
                        page(40..79, null)
                    } else {
                        page(1..40, "more")
                    }
                },
            ),
        ).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            setContent { KobappTheme(formFactor = desktop) { case.content(api) } }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Title 1", substring = true).fetchSemanticsNodes().isNotEmpty() }
            val list = onAllNodes(hasScrollToIndexAction()).onFirst()
            list.performScrollToIndex(39)
            waitUntil(timeoutMillis = UiTimeoutMs) {
                runCatching { list.performScrollToIndex(78) }
                onAllNodes(hasText("Title 79", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(1, later.get(), "requests for the next page")
        }
    }
}
