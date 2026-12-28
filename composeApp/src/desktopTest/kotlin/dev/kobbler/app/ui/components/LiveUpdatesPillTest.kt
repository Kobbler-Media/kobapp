package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Screens fed by the event stream go stale while it is down; this is how a viewer finds out. */
@OptIn(ExperimentalTestApi::class)
class LiveUpdatesPillTest {

    private class Rig {
        var paused by mutableStateOf(false)
        var retries = 0
        val page = FocusRequester()
    }

    /** As AdaptiveScaffold lays it out: the pill sits outside the page's own arrow handling. */
    private fun rig(formFactor: FormFactor, test: DesktopComposeUiTest.(Rig) -> Unit) = runUiTest {
        val rig = Rig()
        setContent {
            KobappTheme(formFactor = formFactor) {
                val focus = LocalFocusManager.current
                Column {
                    LiveUpdatesPill(paused = rig.paused, onRetry = { rig.retries++ })
                    Box(
                        Modifier.onPreviewKeyEvent { event ->
                            event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown && focus.moveFocus(FocusDirection.Up)
                        },
                    ) {
                        KobButton("A row on the page", onClick = {}, modifier = Modifier.focusRequester(rig.page))
                    }
                }
            }
        }
        waitForIdle()
        assertTrue(!pillShown(), "shown while connected")
        rig.paused = true
        waitForIdle()
        assertTrue(pillShown())
        runOnIdle { rig.page.requestFocus() }
        press(Key.DirectionUp)
        onNodeWithText("Retry").assertIsFocused()
        test(rig)
    }

    private fun DesktopComposeUiTest.pillShown() = onAllNodesWithText(LiveUpdatesPausedText).fetchSemanticsNodes().isNotEmpty()

    private val steered = listOf(FormFactor.TV, FormFactor.Desktop)

    @Test
    fun `Retry is reached from the page below, wakes the stream, and is left with down`() {
        for (formFactor in steered) rig(formFactor) { rig ->
            press(Key.Enter)
            assertEquals(1, rig.retries, "$formFactor")
            press(Key.DirectionDown)
            onNodeWithText("A row on the page").assertIsFocused()
        }
    }

    @Test
    fun `focus goes to the page when the pill does`() {
        for (formFactor in steered) rig(formFactor) { rig ->
            rig.paused = false
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertTrue(!pillShown(), "still shown once reconnected")
            onNodeWithText("A row on the page").assertIsFocused()
        }
    }

    @Test
    fun `over a real page, focus returns to it both ways`() {
        for (formFactor in steered) for (leave in listOf("down", "reconnected")) {
            var paused by mutableStateOf(true)
            detailPage(
                Destination.TvShowDetail("show-1"), mapOf(SHOW_PATH to { _ -> showJson() }), formFactor = formFactor,
                above = { LiveUpdatesPill(paused, onRetry = {}) },
            ) {
                val started = focusedText()
                onNodeWithText("Retry").requestFocus()
                if (leave == "down") press(Key.DirectionDown) else paused = false
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                assertEquals(started, focusedText(), "$formFactor $leave: not where the viewer left the page")
                val from = focusedText()
                press(Key.DirectionRight)
                assertTrue(focusedText() != from, "$formFactor $leave: the page's arrows are dead on $from")
            }
        }
    }
}
