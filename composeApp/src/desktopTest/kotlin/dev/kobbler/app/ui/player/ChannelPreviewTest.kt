package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Up and Down on a clear picture show the next channel first, and tune it when the viewer has stopped. */
@OptIn(ExperimentalTestApi::class)
class ChannelPreviewTest {

    private val change = "/api/v1/admin/livetv/sessions/live-1/channel"
    private val waiting = "Changing channel when the bar runs out"

    @AfterTest
    fun forget() = DataCache.clear()

    private fun watching(formFactor: FormFactor = FormFactor.TV, test: ComposeUiTest.(StubServer, GlobalPlayerState) -> Unit) {
        DataCache.clear()
        val state = sceneState(Scene.Tuner)
        StubServer(SceneRoutes + (change to { _ -> """{"session_id":"live-1","channel_id":"c19","method":"direct","direct_url":"http://127.0.0.1:1/x.ts","width":1920,"height":1080}""" })).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Tuner, state, stub.url, formFactor) }
                waitForIdle()
                mainClock.advanceTimeBy(5_500)
                waitForIdle()
                mainClock.autoAdvance = false
                test(stub, state)
            }
        }
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(100)
        waitForIdle()
    }

    private fun ComposeUiTest.pass(ms: Long) {
        mainClock.advanceTimeBy(ms)
        waitForIdle()
    }

    @Test
    fun `up shows the row above and tunes it after a second and a half`() = watching { stub, _ ->
        press(Key.DirectionUp)
        onNodeWithText(waiting).assertExists()
        pass(1_000)
        assertTrue(change !in stub.requestBodies, "tuned before the viewer had stopped")
        press(Key.DirectionUp)
        pass(1_000)
        assertTrue(change !in stub.requestBodies, "a second press did not start the wait again")
        pass(700)
        waitByFrames { "c18" in stub.requestBodies[change].orEmpty() }
        onNodeWithText(waiting).assertDoesNotExist()
    }

    @Test
    fun `ok tunes at once, back stays, and left brings the controls instead`() {
        watching { stub, _ ->
            press(Key.DirectionDown)
            press(Key.DirectionCenter)
            waitByFrames { "c21" in stub.requestBodies[change].orEmpty() }
        }
        for ((key, controls) in listOf(Key.Back to false, Key.DirectionLeft to true)) watching { stub, state ->
            press(Key.DirectionDown)
            press(key)
            pass(2_500)
            assertTrue(change !in stub.requestBodies, "$key changed channel")
            assertEquals("c20", state.mediaId)
            if (controls) onNodeWithContentDescription("Seek").assertExists() else onNodeWithContentDescription("Seek").assertDoesNotExist()
        }
    }

    @Test
    fun `with the controls up the arrows move between them`() = watching { stub, _ ->
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        onNodeWithText(waiting).assertDoesNotExist()
        pass(2_000)
        assertTrue(change !in stub.requestBodies)
    }

    @Test
    fun `number and channel keys work whether the controls are up or not`() = watching { stub, _ ->
        press(Key.DirectionCenter)
        press(Key.Three)
        press(Key.One)
        onNodeWithText("Programme 310").assertExists()
        press(Key.Back)
        press(Key.ChannelUp)
        pass(1_700)
        waitByFrames { "c21" in stub.requestBodies[change].orEmpty() }
    }
}
