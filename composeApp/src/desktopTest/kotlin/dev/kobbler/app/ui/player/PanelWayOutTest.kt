package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.fullscreenKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.navigation.BackInterceptors
import dev.kobbler.app.ui.navigation.LocalBackInterceptors
import dev.kobbler.kobplayer.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PanelWayOutTest {

    private class Panel(val scene: Scene, val button: String, val row: String)

    private val panels = listOf(
        Panel(Scene.Episode, "Episodes", "Season 1 part 3"),
        Panel(Scene.Tuner, "Channels", "Programme 210"),
        Panel(Scene.Iptv, "Switch stream", "feed 2"),
    )

    private fun leaves(formFactor: FormFactor, way: String, press: ComposeUiTest.() -> Unit) = StubServer(SceneRoutes).use { stub ->
        for (panel in panels) runUiTest(width = 1280, height = 720) {
            val player = scenePlayer(panel.scene)
            val backs = BackInterceptors()
            var fullscreenLeft = 0
            setContent {
                CompositionLocalProvider(LocalBackInterceptors provides backs) {
                    Box(Modifier.onPreviewKeyEvent { fullscreenKey(it, isFullscreen = true, backs) { fullscreenLeft++ } }) {
                        ScenePlayer(panel.scene, sceneState(panel.scene), stub.url, formFactor, player)
                    }
                }
            }
            waitForIdle()
            revealControls(formFactor)
            onNodeWithContentDescription(panel.button).performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText(panel.row, substring = true)).fetchSemanticsNodes().isNotEmpty() }
            mainClock.advanceTimeBy(500)
            waitForIdle()

            press()
            mainClock.advanceTimeBy(500)
            waitForIdle()

            val left = onAllNodes(hasText(panel.row, substring = true)).fetchSemanticsNodes()
            assertTrue(left.isEmpty(), "$formFactor, $way: ${panel.button} stayed up")
            assertEquals(PlayerState.PLAYING, player.state.value, "$formFactor, $way: ${panel.button} paused the picture")
            assertEquals(0, fullscreenLeft, "$formFactor, $way: ${panel.button} left fullscreen")
        }
    }

    private fun ComposeUiTest.pressClose() {
        val label = listOf("Close episodes", "Close channels", "Close streams").first { onAllNodesWithContentDescription(it).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription(label).performClick()
    }

    @Test
    fun `a panel's close button closes it`() = listOf(FormFactor.Desktop, FormFactor.Phone).forEach { leaves(it, "close") { pressClose() } }

    @Test
    fun `pressing the picture beside a panel closes it`() =
        listOf(FormFactor.Desktop, FormFactor.Phone).forEach { leaves(it, "picture") { onRoot().performMouseInput { click(Offset(200f, 200f)) } } }

    @Test
    fun `escape closes a panel before it leaves fullscreen`() = leaves(FormFactor.Desktop, "escape") { onRoot().performKeyInput { pressKey(Key.Escape) } }
}
