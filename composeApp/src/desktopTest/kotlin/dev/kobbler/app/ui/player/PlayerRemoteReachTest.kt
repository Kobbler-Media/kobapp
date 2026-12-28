package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Places in the player where a remote or a keyboard used to run out of road. */
@OptIn(ExperimentalTestApi::class)
class PlayerRemoteReachTest {

    private fun playing(scene: Scene, formFactor: FormFactor = FormFactor.TV, setUp: GlobalPlayerState.() -> Unit = {}, test: ComposeUiTest.(FakePlayer) -> Unit) {
        DataCache.clear()
        val state = sceneState(scene).apply(setUp)
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 540) {
                val player = scenePlayer(scene)
                setContent { ScenePlayer(scene, state, stub.url, formFactor, player) }
                settle()
                test(player)
            }
        }
        DataCache.clear()
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    private fun ComposeUiTest.onIt(text: String) =
        onAllNodes(isFocused() and (hasText(text, substring = true) or hasContentDescription(text))).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `a channel with no listing opens its controls on a button that works`() = playing(
        Scene.Iptv,
        setUp = { live.tuned(PlayerChannel("c99", "Quiet", null, null, emptyList(), iptv = live.channel!!.iptv)); live.archived = false; mediaId = "c99" },
    ) {
        press(Key.DirectionCenter)
        assertEquals(1, onAllNodes(isFocused() and hasClickAction()).fetchSemanticsNodes().size)
    }

    @Test
    fun `the full guide can be reached from the channel list`() = playing(Scene.Tuner) {
        press(Key.G)
        repeat(25) { if (!onIt("Channels") && !onIt("Favs")) press(Key.DirectionUp) }
        repeat(3) { if (!onIt("Full guide")) press(Key.DirectionRight) }
        assertTrue(onIt("Full guide"))
        press(Key.DirectionLeft)
        assertTrue(onIt("Favs"))
    }

    @Test
    fun `an empty favourites tab keeps the remote`() = playing(Scene.Tuner, setUp = { live.previous = null }) {
        press(Key.G)
        press(Key.DirectionRight)
        assertTrue(onIt("Favs"))
        press(Key.DirectionLeft)
        assertTrue(onIt("Channel 20"))
    }

    @Test
    fun `closing the channel list over a clear picture gives the keys back to the player`() {
        for ((formFactor, back) in listOf(FormFactor.TV to Key.Back, FormFactor.Desktop to Key.Escape)) playing(Scene.Tuner, formFactor) {
            for (key in listOf(Key.G, back, Key.DirectionCenter)) press(key)
            assertTrue(onAllNodesWithContentDescription("Channels").fetchSemanticsNodes().isNotEmpty(), "$formFactor")
        }
    }

    @Test
    fun `up and down keep changing the volume from a keyboard`() = playing(Scene.Film, FormFactor.Desktop) { player ->
        player.volume.value = 0.5f
        repeat(3) { press(Key.DirectionDown) }
        assertEquals(0.35f, player.volume.value, 0.01f)
    }
}
