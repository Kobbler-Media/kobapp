package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A TV types on keys of ours beside the results; its own keyboard is one of them. */
@OptIn(ExperimentalTestApi::class)
class SearchTvKeyboardTest {

    private val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        WallPath to { _ -> wallOf("""{"type":"movie","id":"m1","title":"Cab Ride"}""") },
        "/api/v1/admin/search/suggestions" to { _ -> """{"suggestions":[{"title":"Cabaret","media_type":"movie","source":"tmdb"}]}""" },
    )

    private fun tv(query: TextFieldState, test: DesktopComposeUiTest.(FocusManager) -> Unit) = runUiTest(width = 904, height = 540) {
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            var manager: FocusManager? = null
            setContent {
                KobappTheme(formFactor = FormFactor.TV) {
                    manager = LocalFocusManager.current
                    var scope by remember { mutableStateOf(SearchScope.All) }
                    SearchOverlay(api, scope, { scope = it }, query, onDismiss = {}, onResultClick = {}, formFactor = FormFactor.TV)
                }
            }
            awaitFocus("a")
            test(manager!!)
        }
    }

    private fun DesktopComposeUiTest.focusIsOn(text: String) = onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isNotEmpty()
    private fun DesktopComposeUiTest.awaitFocus(text: String) = waitUntil("focus on $text", timeoutMillis = UiTimeoutMs) { focusIsOn(text) }
    private fun DesktopComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun DesktopComposeUiTest.onKeys(label: String) = onNode(hasText(label) and hasAnyAncestor(hasTestTag(SearchKeyboardTag)))

    @Test
    fun `the keys type, delete and clear, and keep the focus`() {
        val query = TextFieldState()
        tv(query) { manager ->
            runOnIdle { manager.moveFocus(FocusDirection.Right); manager.moveFocus(FocusDirection.Right) }
            awaitFocus("c")
            press(Key.Enter)
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Cab Ride").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(focusIsOn("c"))
            listOf("a", "b", "Space", "Space", "3").forEach { onKeys(it).performClick() }
            assertEquals("cab 3", query.text.toString())
            repeat(2) { onKeys("Delete").performClick() }
            assertEquals("cab", query.text.toString())
            onKeys("Clear").performClick()
            assertEquals("", query.text.toString())
        }
    }

    @Test
    fun `a keyboard plugged in types wherever the focus is`() {
        val query = TextFieldState()
        tv(query) {
            listOf(Key.C, Key.A, Key.B, Key.Backspace).forEach { press(it) }
            assertEquals("ca", query.text.toString())
        }
    }

    @Test
    fun `the space bar types a space rather than pressing the key under the focus`() {
        val query = TextFieldState("dune")
        tv(query) {
            awaitFocus("a")
            listOf(Key.Spacebar, Key.Two).forEach { press(it) }
            assertEquals("dune 2", query.text.toString())
        }
    }

    @Test
    fun `the remote walks from the keys to the titles under them, the filters and the wall, and back`() {
        tv(TextFieldState("cab")) { manager ->
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Cabaret").fetchSemanticsNodes().isNotEmpty() && onAllNodesWithText("Cab Ride").fetchSemanticsNodes().isNotEmpty() }
            fun step(direction: FocusDirection, to: String) {
                runOnIdle { manager.moveFocus(direction) }
                waitForIdle()
                assertTrue(onAllNodes(hasText(to, substring = true) and isFocused()).fetchSemanticsNodes().isNotEmpty(), "$direction did not reach $to")
            }
            listOf("g", "m", "s", "y", "5", "Space", "TV keyboard", "Cabaret").forEach { step(FocusDirection.Down, it) }
            step(FocusDirection.Right, "Cab Ride")
            runOnIdle { manager.moveFocus(FocusDirection.Up) }
            waitForIdle()
            assertTrue(SearchScope.entries.any { onAllNodes(isFocused() and hasTestTag(searchScopeTag(it))).fetchSemanticsNodes().isNotEmpty() })
            step(FocusDirection.Down, "Cab Ride")
            runOnIdle { manager.moveFocus(FocusDirection.Left) }
            waitForIdle()
            assertEquals(1, onAllNodes(isFocused() and hasAnyAncestor(hasTestTag(SearchKeyboardTag))).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun `picking a title searches for it and moves to the first result`() {
        val query = TextFieldState("cab")
        tv(query) {
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Cabaret").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Cabaret").performClick()
            assertEquals("Cabaret", query.text.toString())
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText("Cab Ride", substring = true) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun `the field is passed over until the TV's own keyboard is asked for`() {
        tv(TextFieldState()) { manager ->
            runOnIdle { manager.moveFocus(FocusDirection.Up) }
            waitForIdle()
            assertEquals(0, onAllNodes(hasTestTag(SearchFieldTag) and isFocused()).fetchSemanticsNodes().size)
            onKeys("TV keyboard").performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasTestTag(SearchFieldTag) and isFocused()).fetchSemanticsNodes().size == 1 }
            runOnIdle { manager.moveFocus(FocusDirection.Down) }
            waitForIdle()
            assertEquals(0, onAllNodes(hasTestTag(SearchFieldTag) and isFocused()).fetchSemanticsNodes().size)
        }
    }
}
