package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.kobplayer.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals

/** The next episode counts itself in from the credits, unless the viewer says or does otherwise. */
@OptIn(ExperimentalTestApi::class)
class NextEpisodeCardTest {

    private class Rig(val state: GlobalPlayerState, val player: FakePlayer) { var finished = 0 }

    private fun watching(creditsMarked: Boolean = true, test: ComposeUiTest.(Rig) -> Unit) {
        val state = sceneState(Scene.Episode)
        if (!creditsMarked) state.skipSegments = emptyList()
        val rig = Rig(state, scenePlayer(Scene.Episode))
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Episode, state, stub.url, FormFactor.TV, rig.player, onFinished = { rig.finished++ }) }
                waitForIdle()
                mainClock.advanceTimeBy(6_000)
                waitForIdle()
                mainClock.autoAdvance = false
                test(rig)
            }
        }
    }

    private fun ComposeUiTest.pass(ms: Long) {
        mainClock.advanceTimeBy(ms)
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        pass(300)
    }

    private fun ComposeUiTest.intoCredits(rig: Rig) {
        rig.player.currentMs.value = 2_910_000
        waitByFrames { onAllNodes(hasText("Play now", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `it starts by itself ten seconds into the credits`() = watching { rig ->
        intoCredits(rig)
        pass(8_000)
        assertEquals(0, rig.finished)
        pass(3_500)
        waitByFrames { rig.finished == 1 }
    }

    @Test
    fun `opening the controls stops the countdown for good`() = watching { rig ->
        intoCredits(rig)
        press(Key.DirectionUp)
        pass(6_000)
        pass(12_000)
        assertEquals(0, rig.finished)
    }

    @Test
    fun `back means the credits, and then the end asks nothing more`() = watching { rig ->
        intoCredits(rig)
        press(Key.Back)
        onNodeWithText("Watch credits").assertDoesNotExist()
        pass(15_000)
        assertEquals(0, rig.finished)
        rig.player.state.value = PlayerState.FINISHED
        waitByFrames { rig.finished == 1 }
    }

    @Test
    fun `with no credits marked the card waits for the end of the file`() = watching(creditsMarked = false) { rig ->
        rig.player.currentMs.value = 2_910_000
        pass(1_000)
        onNodeWithText("Next episode").assertDoesNotExist()
        rig.player.isPlaying.value = false
        rig.player.state.value = PlayerState.FINISHED
        waitByFrames { onAllNodes(hasText("Play now", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        pass(5_000)
        assertEquals(0, rig.finished)
        pass(6_500)
        waitByFrames { rig.finished == 1 }
    }
}
