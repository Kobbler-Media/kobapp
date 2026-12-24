package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runFor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.iptv.IptvSearchPlaceholder
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.LocalFocusScopeStore
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.rememberFocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * IPTV is tens of thousands of channels, so the page leads with what they carry: followed teams
 * and shows, matches on now, favourites and round-the-clock shows, and only then the channels.
 */
@OptIn(ExperimentalTestApi::class)
class IptvPageTest {

    private val now = Clock.System.now()

    private fun programme(id: String, title: String, from: Int, to: Int) =
        """{"id":"$id","channel_id":"i1","title":"$title","start_time":"${now + from.minutes}","stop_time":"${now + to.minutes}"}"""

    private fun query(exchange: HttpExchange) = exchange.requestURI.rawQuery.orEmpty()

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/iptv/epg/favourites" to { _ ->
            """{"grid":[{"channel":{"id":"i1","name":"Sky Sport"},"programs":[${programme("p1", "Derby Day", -10, 50)},${programme("p2", "Post Match", 50, 80)}]}]}"""
        },
        "/api/v1/admin/iptv/favourites" to { _ -> """[{"channel_id":"i1","display_order":0,"created_at":"2026-12-01T00:00:00Z"}]""" },
        "/api/v1/admin/iptv/favourites/i1" to { _ -> "{}" },
        "/api/v1/admin/iptv/groups" to { _ -> """[{"id":"g1","name":"Sports","slug":"sports","channel_count":2}]""" },
        "/api/v1/admin/iptv/events" to { _ ->
            """{"events":[
                {"key":"e1","title":"Magic at Hornets","sides":["Orlando Magic","Charlotte Hornets"],"competition":"NBA","starts_at":"${now - 5.minutes}","live":true,"channels":[{"id":"i2","name":"NBA 01"},{"id":"i7","name":"NBA 02"}]},
                {"key":"e2","title":"Knicks at Jazz","sides":["New York Knicks","Utah Jazz"],"competition":"NBA","starts_at":"${now + 300.minutes}","live":false,"channels":[{"id":"i3","name":"NBA 03"}]}
            ]}"""
        },
        "/api/v1/admin/iptv/always-on" to { _ -> """{"items":[{"title":"Seinfeld","channels":[{"id":"i4","name":"24/7 Seinfeld"}]}],"total":1}""" },
        "/api/v1/admin/iptv/epg" to { _ -> """{"grid":[]}""" },
        "/api/v1/admin/iptv/epg/search" to { _ -> "[]" },
        "/api/v1/admin/livetv/follows" to { exchange ->
            if (exchange.requestMethod == "POST") """{"id":"f9","term":"Utah Jazz","match":"contains"}""" else """{"items":[]}"""
        },
        "/api/v1/admin/livetv/follows/airings" to { _ -> """{"items":[]}""" },
        "/api/v1/admin/iptv/channels" to { exchange ->
            if ("search=" in query(exchange)) """{"items":[{"id":"i6","name":"Hornets TV"}],"total":1}"""
            else """{"items":[{"id":"i5","name":"BBC One","category":"UK"}],"total":1}"""
        },
    )

    private class Outcome {
        val watched = mutableListOf<String>()
        val opened = mutableListOf<String>()
    }

    private val sizes = mapOf(FormFactor.Phone to (400 to 820), FormFactor.Desktop to (1280 to 800), FormFactor.TV to (1280 to 720))

    private fun page(
        formFactor: FormFactor,
        routes: Map<String, (HttpExchange) -> String> = this.routes,
        size: Pair<Int, Int> = sizes.getValue(formFactor),
        covered: () -> Boolean = { false },
        ready: String = "Derby Day",
        body: DesktopComposeUiTest.(Outcome, StubServer) -> Unit,
    ) {
        val (w, h) = size
        val outcome = Outcome()
        runUiTest(width = w, height = h) {
            DataCache.clear()
            StubServer(routes).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    val auth = AuthState(rememberCoroutineScope(), formFactor)
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides rememberFocusScopeStore()) {
                        KobappTheme(formFactor = formFactor) {
                            FocusScopeHost(id = "iptv") {
                                Box(Modifier.focusInert(covered())) {
                                    IptvScreen(
                                        api = api,
                                        formFactor = formFactor,
                                        onWatch = { outcome.watched += it.id },
                                        onChannelClick = { outcome.opened += it.id },
                                    )
                                }
                            }
                        }
                    }
                }
                waitFor(ready)
                waitForIdle()
                body(outcome, stub)
            }
        }
    }

    @Test
    fun `on a phone the search field waits to be tapped`() {
        val field = hasSetTextAction()
        // Desktop lets a card take focus where a touchscreen refuses it, so here there are none.
        val bare = routes.mapValues { (path, answer) ->
            when (path.substringAfterLast('/')) {
                "events" -> { _ -> """{"events":[]}""" }
                "always-on", "channels" -> { _ -> """{"items":[],"total":0}""" }
                "favourites" -> if ("epg" in path) { _ -> """{"grid":[]}""" } else { _ -> "[]" }
                "groups" -> { _ -> "[]" }
                else -> answer
            }
        }
        for (size in listOf(400 to 820, 820 to 400)) {
            var covered by mutableStateOf(false)
            page(FormFactor.Phone, bare, size = size, covered = { covered }, ready = IptvSearchPlaceholder) { _, _ ->
                mainClock.advanceTimeBy(2_000)
                waitForIdle()
                onNode(field).assertIsNotFocused()
                onNode(field).performClick()
                waitForIdle()
                onNode(field).assertIsFocused()

                runOnIdle { covered = true }
                waitForIdle()
                runOnIdle { covered = false }
                mainClock.advanceTimeBy(2_000)
                waitForIdle()
                onNode(field).assertIsNotFocused()
            }
        }
    }

    @Test
    fun `on a phone held sideways every sheet shows its buttons without scrolling`() {
        val art = "\"image_url\":\"http://127.0.0.1:1/x.jpg\""
        val pictured = routes +
            ("/api/v1/admin/iptv/epg/favourites" to { ex -> routes.getValue("/api/v1/admin/iptv/epg/favourites")(ex).replace("\"title\":\"Derby Day\"", "\"title\":\"Derby Day\",$art,\"description\":\"${"A long account of the day. ".repeat(12)}\"") }) +
            ("/api/v1/admin/iptv/always-on" to { _ -> """{"items":[{"title":"Seinfeld",$art,"channels":[{"id":"i4","name":"24/7 Seinfeld"},{"id":"i8","name":"Seinfeld 2"}]}],"total":1}""" })
        for (title in listOf("Derby Day", "Orlando Magic", "Seinfeld")) page(FormFactor.Phone, pictured, size = 780 to 360, ready = "Orlando Magic") { _, _ ->
            scrollTo(title)
            onAllNodesWithText(title).onFirst().performTouchInput { longClick() }
            waitForIdle()
            val watch = onNodeWithText("Watch").getUnclippedBoundsInRoot()
            assertTrue(watch.bottom <= 360.dp && watch.height >= 36.dp, "$title: Watch is $watch")
        }
    }

    private fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.waitFor(text: String) = waitUntil("'$text' is shown", UiTimeoutMs) { has(text) }

    private fun DesktopComposeUiTest.scrollTo(text: String) {
        onNodeWithTag(IptvListTag).performScrollToNode(hasText(text))
        waitForIdle()
    }

    private fun DesktopComposeUiTest.press(text: String) {
        onAllNodesWithText(text).onFirst().performClick()
        waitForIdle()
    }

    private fun on(vararg formFactors: FormFactor, check: DesktopComposeUiTest.(Outcome, StubServer) -> Unit) {
        val failures = formFactors.mapNotNull { ff ->
            runCatching { page(ff) { outcome, stub -> check(outcome, stub) } }
                .exceptionOrNull()?.let { "$ff: ${it.message?.lineSequence()?.first()}" }
        }
        assertEquals(emptyList(), failures)
    }

    private fun everywhere(check: DesktopComposeUiTest.(Outcome, StubServer) -> Unit) = on(*FormFactor.entries.toTypedArray(), check = check)

    @Test
    fun `matches, favourites and round-the-clock shows come before the channels`() = everywhere { _, _ ->
        listOf("Live events", "Orlando Magic", "Your channels", "Derby Day").forEach { assertTrue(has(it), "'$it' is not on the page") }
        listOf("Always on", "All channels", "BBC One").forEach { scrollTo(it) }
    }

    @Test
    fun `it opens at the top however late the matches arrive`() = page(
        FormFactor.TV,
        routes + ("/api/v1/admin/iptv/events" to { exchange -> Thread.sleep(700); routes.getValue("/api/v1/admin/iptv/events")(exchange) }),
    ) { _, _ ->
        runFor(300)
        assertTrue(onNodeWithText("Live events").getUnclippedBoundsInRoot().top >= onNodeWithTag(IptvListTag).getUnclippedBoundsInRoot().top)
        assertTrue(onAllNodes(isFocused() and hasText("Orlando Magic", substring = true)).fetchSemanticsNodes().isNotEmpty(), "the first match is not focused")
    }

    @Test
    fun `a match that is on plays its best stream`() = everywhere { outcome, _ ->
        press("Orlando Magic")
        assertEquals(listOf("i2"), outcome.watched)
    }

    @Test
    fun `a match offers its other streams`() = everywhere { outcome, _ ->
        onAllNodesWithText("Orlando Magic").onFirst().performTouchInput { longClick() }
        waitForIdle()
        press("NBA 02")
        assertEquals(listOf("i7"), outcome.watched)
    }

    @Test
    fun `following a team puts its match first`() = everywhere { _, stub ->
        press("Utah Jazz")
        onAllNodes(hasContentDescription("Follow Utah Jazz")).let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies["/api/v1/admin/livetv/follows"]?.let { "Utah Jazz" in it && "contains" in it } == true }
        waitFor("Your teams and shows, wherever they turn up.".takeIf { !tv() } ?: "Following")
    }

    private fun DesktopComposeUiTest.tv() = onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()

    @Test
    fun `picking what a favourite has on plays it, and its page is a press away`() = everywhere { outcome, _ ->
        press("Derby Day")
        assertEquals(listOf("i1"), outcome.watched)
        onNodeWithContentDescription("Sky Sport schedule").performClick()
        waitForIdle()
        assertEquals(listOf("i1"), outcome.opened)
    }

    @Test
    fun `a round-the-clock show plays`() = everywhere { outcome, _ ->
        scrollTo("Always on")
        press("Seinfeld")
        assertEquals(listOf("i4"), outcome.watched)
    }

    @Test
    fun `one search covers matches and channels, and can be followed`() = on(FormFactor.Phone, FormFactor.Desktop) { _, stub ->
        onNode(hasSetTextAction()).performTextInput("hornets")
        waitUntil("the match and the channel are left", UiTimeoutMs) { has("Hornets TV") && has("Orlando Magic") && !has("New York Knicks") && !has("Derby Day") }
        press("Follow “hornets”")
        waitUntil(timeoutMillis = UiTimeoutMs) { stub.requestBodies["/api/v1/admin/livetv/follows"]?.contains("hornets") == true }
    }

    @Test
    fun `un-favouriting a favourite removes it`() = on(FormFactor.Phone, FormFactor.Desktop) { _, stub ->
        onNodeWithContentDescription("Remove favourite Sky Sport").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { "/api/v1/admin/iptv/favourites/i1" in stub.requestBodies }
    }

    /** A focus ring is drawn outside its row, and the list clips at its own top edge. */
    @Test
    fun `the first row leaves room above it for its focus ring`() = page(FormFactor.TV) { _, _ ->
        val list = onNodeWithTag(IptvListTag).getUnclippedBoundsInRoot()
        val first = onAllNodesWithText("Orlando Magic").onFirst().getUnclippedBoundsInRoot()
        assertTrue(first.top - list.top >= 8.dp, "the first row sits ${first.top - list.top} under the list's clip")
    }
}
