package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The skip editor one step at a time, as a remote drives it. */
@OptIn(ExperimentalTestApi::class)
class SkipEditorRemoteTest {

    private val segments = "/api/v1/admin/tv/episodes/files/file-1/skip-segments"

    private val oneCredits = """{"segments":[{"segment_type":"credits","start_seconds":2903.0,"end_seconds":3100.0}]}"""

    private fun editing(body: String = oneCredits, test: ComposeUiTest.(StubServer, GlobalPlayerState, FakePlayer) -> Unit) {
        val state = sceneState(Scene.Episode)
        val player = scenePlayer(Scene.Episode)
        StubServer(SceneRoutes + (segments to { _ -> body })).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Episode, state, stub.url, FormFactor.TV, player) }
                waitForIdle()
                revealControls(FormFactor.TV)
                onNodeWithContentDescription("More").performClick()
                settle()
                onNodeWithContentDescription("Edit skip points").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText("Which part?")).fetchSemanticsNodes().isNotEmpty() }
                settle()
                test(stub, state, player)
            }
        }
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    @Test
    fun `pick, start, end, save`() = editing { stub, state, _ ->
        press(Key.DirectionCenter)
        onNodeWithText("Credits starts at 48:20", substring = true).assertExists()
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        onNodeWithText("Credits ends at", substring = true).assertExists()
        press(Key.DirectionCenter)
        onNodeWithText("Try the skip").assertExists()
        press(Key.DirectionCenter)
        waitUntil(timeoutMillis = UiTimeoutMs) { "2903" in stub.requestBodies[segments].orEmpty() }
        waitUntil(timeoutMillis = UiTimeoutMs) { state.skipSegments.any { it.startSeconds == 2903.0 } }
        onNodeWithText("Edit skip points").assertDoesNotExist()
    }

    @Test
    fun `play runs the picture and ok stops the end there`() = editing { _, _, player ->
        press(Key.DirectionCenter)
        press(Key.MediaPlayPause)
        assertTrue(player.isPlaying.value)
        player.currentMs.value = 2_890_000
        press(Key.DirectionCenter)
        onNodeWithText("Credits ends at", substring = true).assertExists()
        press(Key.DirectionCenter)
        onNodeWithText("Set it again").performClick()
        settle()
        onNodeWithText("Credits starts at 48:10", substring = true).assertExists()
    }

    @Test
    fun `removing the only part can be saved`() = editing { stub, state, _ ->
        repeat(3) { press(Key.DirectionCenter) }
        repeat(4) { press(Key.DirectionRight) }
        onNodeWithText("Remove").assertIsFocused()
        press(Key.DirectionCenter)
        onNodeWithText("Save").assertIsFocused()
        press(Key.DirectionCenter)
        waitUntil(timeoutMillis = UiTimeoutMs) { segments in stub.requestBodies }
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText("Edit skip points")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `every one of many parts can be walked to and seen`() {
        val many = (0 until 14).joinToString(",", """{"segments":[""", "]}") { """{"segment_type":"credits","start_seconds":${it * 200 + 10}.0,"end_seconds":${it * 200 + 60}.0}""" }
        editing(many) { _, _, _ ->
            repeat(16) { press(Key.DirectionRight) }
            onNodeWithText("Add").assertIsFocused()
            val at = onNodeWithText("Add").getBoundsInRoot()
            assertTrue(at.right <= 960.dp && at.right - at.left > 40.dp, "Add is at $at")
        }
    }

    @Test
    fun `back leaves at any step and saves nothing`() {
        for (steps in 0..2) editing { stub, state, _ ->
            repeat(steps) { press(Key.DirectionCenter) }
            if (steps > 0) press(Key.DirectionRight)
            press(Key.Back)
            onNodeWithText("Edit skip points").assertDoesNotExist()
            assertTrue(segments !in stub.requestBodies, "saved after $steps steps")
            assertEquals(2_900.0, state.skipSegments.single().startSeconds)
        }
    }
}
