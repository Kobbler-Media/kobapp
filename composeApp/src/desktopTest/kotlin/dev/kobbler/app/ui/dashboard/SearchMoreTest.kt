package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SearchMoreTest {

    private val hits = (1..40).joinToString(",", """{"top_hits":[""", """,{"type":"movie","id":"m1","title":"Blockbuster"}],"remaining":[]}""") { """{"type":"book","id":"b$it","title":"Block $it."}""" }

    private fun DesktopComposeUiTest.pressOk(label: String, at: Int) {
        onNode(hasScrollToIndexAction()).performScrollToIndex(at)
        waitForIdle()
        onNodeWithText(label, substring = true).requestFocus()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test
    fun `more moves on to the first result it brings, and less goes back to the top of them`() {
        // Searching everything lifts the best book out to the top results, so the list starts one later.
        val cases = listOf(SearchScope.Books to 1, SearchScope.All to 2)
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) for ((scope, first) in cases) runUiTest(width = 960, height = 540) {
            StubServer(mapOf("/api/v1/admin/search" to { _ -> hits })).use { stub ->
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        FocusScopeHost(id = "search", store = FocusScopeStore()) {
                            SearchOverlay(
                                api = KobblerApi(HttpClient(), stub.url, "token"), scope = scope, scopes = listOf(scope), onScopeChange = {},
                                query = rememberTextFieldState("block"), onDismiss = {}, onResultClick = {}, formFactor = formFactor, autoFocusQuery = false,
                            )
                        }
                    }
                }
                waitUntil("$formFactor $scope: results", UiTimeoutMs) { onAllNodesWithText("Block 1.").fetchSemanticsNodes().isNotEmpty() }
                pressOk("More (", at = 7 + 2 * (first - 1))
                onNodeWithText("Block ${first + 5}.").assertIsFocused().assertIsDisplayed()
                pressOk("Show less", at = 40 + 2 * (first - 1))
                onNodeWithText("Block $first.").assertIsFocused().assertIsDisplayed()
            }
        }
    }
}
