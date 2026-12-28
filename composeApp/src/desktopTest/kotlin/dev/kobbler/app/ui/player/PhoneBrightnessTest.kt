package dev.kobbler.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackLifecycle
import dev.kobbler.app.runUiTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Released = -1f

@OptIn(ExperimentalTestApi::class)
class PhoneBrightnessTest {

    @BeforeTest
    fun dimScreen() {
        PlaybackLifecycle.setBrightnessLock(Released)
        PlaybackLifecycle.systemBrightness = 0.2f
    }

    @AfterTest
    fun restore() {
        PlaybackLifecycle.setBrightnessLock(Released)
        PlaybackLifecycle.systemBrightness = 1f
    }

    private fun playing(check: ComposeUiTest.(leave: () -> Unit) -> Unit) = StubServer(SceneRoutes).use { stub ->
        runUiTest(width = 844, height = 390) {
            var up by mutableStateOf(true)
            val state = sceneState(Scene.Film)
            setContent { if (up) ScenePlayer(Scene.Film, state, stub.url, FormFactor.Phone) }
            settle()
            check { up = false; settle() }
        }
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun ComposeUiTest.dragLeftSide(dy: Float) {
        onRoot().performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            repeat(4) { moveBy(Offset(0f, dy / 4)) }
            up()
        }
        settle()
    }

    @Test
    fun `playing leaves the screen at the brightness the phone chose`() = playing {
        assertEquals(Released, PlaybackLifecycle.brightnessLock)
    }

    @Test
    fun `a drag starts from the screen's own brightness and holds until the player closes`() = playing { leave ->
        dragLeftSide(dy = -40f)
        val held = PlaybackLifecycle.brightnessLock
        assertTrue(held > 0.2f && held < 0.5f, "held at $held")
        leave()
        assertEquals(Released, PlaybackLifecycle.brightnessLock)
    }

    @Test
    fun `a brightness dragged to in one title is not forced on the next`() {
        playing { leave ->
            dragLeftSide(dy = -40f)
            leave()
        }
        playing { assertEquals(Released, PlaybackLifecycle.brightnessLock) }
    }
}
