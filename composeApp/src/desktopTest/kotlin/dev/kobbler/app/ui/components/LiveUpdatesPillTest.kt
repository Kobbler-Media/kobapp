package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Screens fed by the event stream go stale while it is down; this is how a viewer finds out. */
@OptIn(ExperimentalTestApi::class)
class LiveUpdatesPillTest {

    @Test
    fun `a remote reaches Retry from the page below it, and it wakes the stream`() = runUiTest {
        var paused by mutableStateOf(false)
        var retries = 0
        val page = FocusRequester()
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                val focus = LocalFocusManager.current
                // What DesktopScaffold does with a remote's arrows while a page holds focus.
                Column(
                    Modifier.onPreviewKeyEvent { event ->
                        event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown && focus.moveFocus(FocusDirection.Up)
                    },
                ) {
                    LiveUpdatesPill(paused = paused, onRetry = { retries++ })
                    KobButton("A row on the page", onClick = {}, modifier = Modifier.testTag("page").focusRequester(page))
                }
            }
        }
        waitForIdle()
        assertTrue(onAllNodesWithText(LiveUpdatesPausedText).fetchSemanticsNodes().isEmpty(), "shown while connected")
        paused = true
        waitForIdle()
        onNodeWithText(LiveUpdatesPausedText).assertExists()
        runOnIdle { page.requestFocus() }
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        waitForIdle()
        onNodeWithText("Retry").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(1, retries)
        paused = false
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(onAllNodesWithText(LiveUpdatesPausedText).fetchSemanticsNodes().isEmpty(), "still shown once reconnected")
    }
}
