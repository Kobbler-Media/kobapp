package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappDimens
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalKobappDimens
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.holdOk
import dev.kobbler.app.ui.components.pressOkInMenu
import dev.kobbler.app.ui.navigation.wideDimens
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WatchlistScreenTest {

    private val discover = """{"watch_next":[{"media_type":"movie","media_id":"m1","title":"Queued","link":"/movies/m1","progress_percent":40}],"recently_added":[],"sections":[]}"""
    private val upcoming = """{"items":[{"media_type":"tv","id":"e1","title":"Next Show","subtitle":"S02E01 - Return","date":"${localToday()}","link":"/tv/episodes/e1","reason":"watchlist"}]}"""

    private fun entry(type: String, id: String, title: String, link: String, day: Int) =
        """{"media_type":"$type","media_id":"$id","title":"$title","subtitle":null,"image_url":null,"link":"$link","added_at":"2026-12-0${day}T00:00:00Z"}"""

    private val listed = listOf(
        entry("movie", "f1", "Older Film", "/movies/f1", 1),
        entry("show", "s1", "Newer Show", "/tv/s1", 3),
        entry("show", "l1", "A League", "/sports/l1", 2),
    )

    private class Seen {
        val links = CopyOnWriteArrayList<String>()
        val removals = CopyOnWriteArrayList<String>()
    }

    private fun watchlist(
        formFactor: FormFactor,
        entries: List<String> = listed,
        rows: Boolean = true,
        removeCode: Int = 200,
        test: DesktopComposeUiTest.(Seen) -> Unit,
    ) {
        val (width, height) = when (formFactor) {
            FormFactor.Phone -> 412 to 1400
            FormFactor.TV -> 960 to 540
            FormFactor.Desktop -> 1280 to 1200
        }
        runUiTest(width = width, height = height) {
            val seen = Seen()
            val routes = mapOf<String, (HttpExchange) -> String>(
                "/api/v1/admin/watchlist" to { _ -> entries.filterNot { e -> seen.removals.any { it in e } }.joinToString(",", "[", "]") },
                "/api/v1/admin/watchlist/show/s1" to { ex -> if (removeCode == 200) seen.removals += "s1"; ex.requestMethod },
                "/api/v1/admin/discover" to { _ -> if (rows) discover else """{"watch_next":[],"recently_added":[],"sections":[]}""" },
                "/api/v1/admin/up-next/upcoming" to { _ -> if (rows) upcoming else """{"items":[]}""" },
            )
            StubServer(routes, codes = mapOf("/api/v1/admin/watchlist/show/s1" to removeCode)).use { stub ->
                DataCache.clear()
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        val dimens = if (formFactor == FormFactor.Phone) KobappDimens() else wideDimens(KobappDimens(), width.dp, tv = formFactor == FormFactor.TV)
                        CompositionLocalProvider(LocalKobappDimens provides dimens) {
                            FocusScopeHost(id = "watchlist") {
                                WatchlistScreen(api = api, formFactor = formFactor, onOpenLink = { seen.links += it }, onContinueClick = { seen.links += "play ${it.id}" })
                            }
                        }
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { shown("Watchlist") }
                waitForIdle()
                test(seen)
            }
        }
    }

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.readingOrder(vararg titles: String) = titles.sortedWith(
        compareBy({ onAllNodesWithText(it).onFirst().fetchSemanticsNode().positionInRoot.y }, { onAllNodesWithText(it).onFirst().fetchSemanticsNode().positionInRoot.x }),
    )

    @Test
    fun `what is ready, what is coming, and the list with its newest first`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop)) watchlist(formFactor) { seen ->
            for (text in listOf("Ready to watch", "Queued", "Coming up", "Next Show", "Today", "On your watchlist")) assertTrue(shown(text), "$formFactor: no $text")
            assertEquals(listOf("Newer Show", "A League", "Older Film"), readingOrder("A League", "Newer Show", "Older Film"), "$formFactor")
            assertTrue(shown("Sports league") && shown("TV show") && shown("Movie"), "$formFactor: kinds missing")
            for (title in listOf("Queued", "Next Show", "Newer Show", "A League", "Older Film")) onAllNodesWithText(title).onFirst().performClick()
            assertEquals(listOf("play m1", "/tv/episodes/e1", "/tv/s1", "/sports/l1", "/movies/f1"), seen.links.toList())
        }
    }

    @Test
    fun `an empty list says how to fill it`() = watchlist(FormFactor.Phone, entries = emptyList(), rows = false) {
        assertTrue(shown("Add a movie or show to your watchlist to keep it here."))
        assertTrue(!shown("Ready to watch") && !shown("Coming up"))
    }

    @Test
    fun `holding a cover takes it off the list`() = watchlist(FormFactor.Desktop) { seen ->
        onNodeWithText("Newer Show").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithText("Remove from watchlist").performClick()
        waitUntil("removed", UiTimeoutMs) { seen.removals.toList() == listOf("s1") && !shown("Newer Show") }
        waitUntil("said so", UiTimeoutMs) { shown("Removed Newer Show from your watchlist") }
        assertTrue(shown("Older Film"))
    }

    @Test
    fun `a cover the server would not remove comes back`() = watchlist(FormFactor.Desktop, removeCode = 500) {
        onNodeWithText("Newer Show").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithText("Remove from watchlist").performClick()
        waitUntil("said so", UiTimeoutMs) { shown("Could not remove Newer Show") }
        assertTrue(shown("Newer Show"))
    }

    @Test
    fun `on a remote, removing a cover leaves focus on the page`() = watchlist(FormFactor.TV, rows = false) { seen ->
        waitUntil("the first cover is focused", UiTimeoutMs) { focused("Newer Show") }
        holdOk(onAllNodesWithText("Newer Show").onFirst())
        pressOkInMenu()
        waitUntil("removed", UiTimeoutMs) { seen.removals.toList() == listOf("s1") && !shown("Newer Show") }
        waitUntil("focus on another cover", UiTimeoutMs) { focused("A League") || focused("Older Film") }
    }

    private fun DesktopComposeUiTest.focused(text: String) = onAllNodes(isFocused()).fetchSemanticsNodes().any { node ->
        generateSequence(listOf(node)) { level -> level.flatMap { it.children }.ifEmpty { null } }.flatten()
            .any { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.any { it.text == text } }
    }
}
