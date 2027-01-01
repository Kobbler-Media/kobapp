package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.ui.components.ConfirmKeyHold
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** On a remote the picture plays, the words one step right open the episode, and its menu is one further, in a modal that gives the focus back. */
@OptIn(ExperimentalTestApi::class)
class EpisodeRowRemoteTest {

    @Test
    fun `right from an episode is its menu, whose Back returns to it`() = showPage {
        moveUntil(Key.DirectionDown, { it == "Play episode 1" }, maxSteps = 8)
        press(Key.DirectionRight)
        assertEquals(true, focusedText()?.startsWith("S3E1 title"))
        press(Key.DirectionRight)
        assertEquals("Episode 1 options", focusedText())
        press(Key.Enter)
        waitUntil("the menu", UiTimeoutMs) { focusedText() == "Mark as watched" }
        assertTrue(onAllNodesWithText("S3E1 title").fetchSemanticsNodes().size == 2, "the menu does not say which episode")
        press(Key.Back)
        assertFocusSettlesOn("Episode 1 options")
        press(Key.DirectionDown)
        assertEquals("Episode 2 options", focusedText())
    }

    @Test
    fun `the menu marks the episode watched`() = showPage { stub ->
        moveUntil(Key.DirectionDown, { it == "Play episode 1" }, maxSteps = 8)
        press(Key.DirectionRight)
        assertEquals(true, focusedText()?.startsWith("S3E1 title"))
        press(Key.DirectionRight)
        press(Key.Enter)
        waitUntil("the menu", UiTimeoutMs) { focusedText() == "Mark as watched" }
        press(Key.Enter)
        waitUntil("saved", UiTimeoutMs) { "/api/v1/admin/tv/episodes/e3-1/watch-state" in stub.requestBodies }
        assertFocusSettlesOn("Episode 1 options")
    }

    @Test
    fun `OK let go wherever focus went is not taken for held`() = showPage {
        moveUntil(Key.DirectionDown, { it == "Play episode 1" }, maxSteps = 8)
        for (away in listOf(Key.DirectionRight, Key.DirectionUp)) {
            onAllNodes(isRoot()).onLast().performKeyInput {
                keyDown(Key.Enter)
                pressKey(away)
                keyUp(Key.Enter)
            }
            waitForIdle()
            assertFalse(ConfirmKeyHold.held, "let go on ${focusedText()}")
        }
    }

    @Test
    fun `OK let go on the options button does not cost the menu its first press`() = showPage { stub ->
        moveUntil(Key.DirectionDown, { it == "Play episode 1" }, maxSteps = 8)
        onAllNodes(isRoot()).onLast().performKeyInput {
            keyDown(Key.Enter)
            repeat(2) { pressKey(Key.DirectionRight) }
            keyUp(Key.Enter)
        }
        assertFocusSettlesOn("Episode 1 options")
        press(Key.Enter)
        waitUntil("the menu", UiTimeoutMs) { focusedText() == "Mark as watched" }
        press(Key.Enter)
        waitUntil("saved", UiTimeoutMs) { "/api/v1/admin/tv/episodes/e3-1/watch-state" in stub.requestBodies }
    }
}
