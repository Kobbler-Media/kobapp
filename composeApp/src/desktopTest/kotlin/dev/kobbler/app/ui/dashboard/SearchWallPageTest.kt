package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.UserSettings
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One wall of everything found, which nothing that answers later may move. */
@OptIn(ExperimentalTestApi::class)
class SearchWallPageTest {

    private val walls = AtomicInteger()
    private val wall = wallOf(
        """{"type":"movie","id":"m1","title":"Blockbuster","year":2021}""",
        """{"type":"book","id":"b1","title":"Blockchain"}""",
        *(1..8).map { """{"type":"tv_episode","id":"e$it","show_title":"Show","display_title":"Block Episode $it."}""" }.toTypedArray(),
        known = listOf(knownTitle("7", "Block Party")),
    )

    private val films = """{"results":[{"external_id":"7","title":"Block Party","year":2020},{"external_id":"8","title":"Faraway","year":2001}]}"""

    private fun routes(wallGate: CountDownLatch? = null, lateGate: CountDownLatch? = null) = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        WallPath to { _ -> wallGate?.await(20, TimeUnit.SECONDS); walls.incrementAndGet(); wall },
        "/api/v1/admin/video-metadata/search/movies" to { _ -> lateGate?.await(20, TimeUnit.SECONDS); films },
        "/api/v1/admin/video-metadata/search/tv" to { _ -> """{"results":[]}""" },
    )

    private fun eachFormFactor(check: (FormFactor) -> Unit) {
        val failures = FormFactor.entries.mapNotNull { ff ->
            runCatching { check(ff) }.exceptionOrNull()?.let { "${ff.name}: ${it.message?.lineSequence()?.first()}" }
        }
        assertEquals(emptyList(), failures)
    }

    private fun page(formFactor: FormFactor, routes: Map<String, (com.sun.net.httpserver.HttpExchange) -> String>, query: TextFieldState = TextFieldState("block"), test: DesktopComposeUiTest.() -> Unit) =
        runUiTest(width = 1280, height = 1100) {
            UserSettings.remove("search_recents")
            walls.set(0)
            StubServer(routes).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        var scope by remember { mutableStateOf(SearchScope.All) }
                        SearchOverlay(
                            api = api, scope = scope, onScopeChange = { scope = it }, query = query, onDismiss = {}, onResultClick = {},
                            scopes = SearchScope.entries - SearchScope.LiveTv - SearchScope.Iptv, formFactor = formFactor, autoFocusQuery = false,
                        )
                    }
                }
                test()
            }
        }

    private fun DesktopComposeUiTest.has(text: String) =
        listOf(onAllNodesWithText(text, substring = true), onAllNodesWithContentDescription(text, substring = true))
            .any { it.fetchSemanticsNodes().isNotEmpty() }
    private fun DesktopComposeUiTest.await(text: String) = waitUntil(text, timeoutMillis = UiTimeoutMs) { has(text) }
    private fun DesktopComposeUiTest.place(text: String): Rect = onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun `a slow TMDB adds its titles under the wall and moves nothing`() = eachFormFactor { ff ->
        val gate = CountDownLatch(1)
        page(ff, routes(lateGate = gate)) {
            await("Block Party")
            await("Checking for more titles")
            val titles = listOf("Blockbuster", "Blockchain", "Block Party", "Block Episode 1.")
            val before = titles.map { place(it) }
            gate.countDown()
            await("Faraway")
            assertEquals(before, titles.map { place(it) })
            assertTrue(place("Faraway").top > before.maxOf { it.bottom })
            assertTrue(!has("Checking for more titles"))
        }
    }

    @Test
    fun `what is found late is announced over the wall, and one press goes to it`() = eachFormFactor { ff ->
        val gate = CountDownLatch(1)
        val many = wallOf(*(1..60).map { """{"type":"movie","id":"m$it","title":"Blockbuster $it."}""" }.toTypedArray())
        page(ff, routes(lateGate = gate) + mapOf(WallPath to { _ -> many })) {
            await("Blockbuster 1.")
            await("Checking for more titles")
            val first = place("Blockbuster 1.")
            gate.countDown()
            await("2 more found")
            assertTrue(!has("Faraway"), "already on screen, so the jump proves nothing")
            assertEquals(first, place("Blockbuster 1."))
            onNodeWithText("2 more found").performClick()
            await("Faraway")
            if (ff == FormFactor.TV) waitUntil("the first of them has focus", UiTimeoutMs) {
                onAllNodes(hasText("Block Party", substring = true) and isFocused()).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun `a search with nothing yet says it is still looking, and then that there is no more`() = eachFormFactor { ff ->
        val gate = CountDownLatch(1)
        val none = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
            WallPath to { _ -> wallOf() },
            "/api/v1/admin/video-metadata/search/movies" to { _ -> gate.await(20, TimeUnit.SECONDS); """{"results":[]}""" },
            "/api/v1/admin/video-metadata/search/tv" to { _ -> """{"results":[]}""" },
            "/api/v1/admin/metadata/search" to { _ -> """{"results":[]}""" },
        )
        page(ff, none) {
            await("Nothing yet for “block”. Still checking")
            gate.countDown()
            await("Nothing found for “block”")
        }
    }

    @Test
    fun `a source that fails is owned up to over the wall`() = eachFormFactor { ff ->
        page(ff, routes() - "/api/v1/admin/video-metadata/search/movies") {
            await("Couldn't check everywhere")
        }
    }

    @Test
    fun `a TMDB that answers first waits for the wall it goes under`() = eachFormFactor { ff ->
        val gate = CountDownLatch(1)
        page(ff, routes(wallGate = gate)) {
            await("Checking for more titles")
            mainClock.advanceTimeBy(1_500)
            Thread.sleep(300)
            waitForIdle()
            assertTrue(!has("Faraway"))
            gate.countDown()
            await("Faraway")
            assertTrue(place("Faraway").top > place("Blockbuster").top)
        }
    }

    @Test
    fun `the filters count what was found and narrow it without asking again`() = eachFormFactor { ff ->
        page(ff, routes()) {
            await("Faraway")
            assertEquals(listOf("All  11", "Movies  2", "TV  8", "Sports", "Books  1"), scopeLabels())
            assertTrue(!has("Block Episode 7."), "episodes crowd out the rest")
            pickScope(SearchScope.Tv)
            await("Block Episode 7.")
            assertTrue(!has("Blockbuster"))
            pickScope(SearchScope.Books)
            await("Blockchain")
            assertTrue(!has("Block Episode"))
            assertEquals(1, walls.get())
        }
    }

    @Test
    fun `the last wall stays up until the next one is there`() = eachFormFactor { ff ->
        val query = TextFieldState("block")
        page(ff, routes(), query) {
            await("Blockbuster")
            runOnIdle { query.edit { append("b") } }
            waitForIdle()
            assertTrue(has("Blockbuster"))
            waitUntil(timeoutMillis = UiTimeoutMs) { walls.get() == 2 }
            waitForIdle()
            assertTrue(has("Blockbuster"))
            runOnIdle { query.clearText() }
            waitUntil(timeoutMillis = UiTimeoutMs) { !has("Blockbuster") }
        }
    }

    @Test
    fun `the bar has a back arrow except on tv, where the remote has one`() = eachFormFactor { ff ->
        page(ff, routes(), TextFieldState()) {
            assertEquals(if (ff == FormFactor.TV) 0 else 1, onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size)
        }
    }
}
