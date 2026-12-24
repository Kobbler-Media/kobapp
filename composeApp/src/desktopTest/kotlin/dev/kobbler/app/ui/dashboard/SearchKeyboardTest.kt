package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SearchKeyboardTest {

    @Test
    fun `search opens ready to type, and back from a result leaves the keyboard down`() {
        val hits = """{"top_hits":[],"remaining":[{"type":"movie","id":"m1","title":"Block Movie"}]}"""
        StubServer(mapOf("/api/v1/admin/search" to { _ -> hits })).use { stub ->
            runUiTest(width = 400, height = 820) {
                var open by mutableStateOf(true)
                val session = SearchSession()
                val query = TextFieldState("block")
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    KobappTheme(formFactor = FormFactor.Phone) {
                        if (open) SearchOverlay(api, SearchScope.All, {}, query, onDismiss = { open = false }, onResultClick = { open = false }, formFactor = FormFactor.Phone, session = session)
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Block Movie").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag(SearchFieldTag).assertIsFocused()

                onAllNodesWithText("Block Movie").onFirst().performClick()
                waitForIdle()
                // A row that is gone can't take focus back, as no row can on a touchscreen.
                runOnIdle { session.library = null; open = true }
                mainClock.advanceTimeBy(2_000)
                waitForIdle()
                onNodeWithTag(SearchFieldTag).assertIsNotFocused()
            }
        }
    }
}
