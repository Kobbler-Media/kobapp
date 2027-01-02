package dev.kobbler.app.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.kobplayer.TrackInfo
import dev.kobbler.kobplayer.ui.HoverLabelDelayMs
import dev.kobbler.kobplayer.ui.OverlayChapter
import dev.kobbler.kobplayer.ui.PlayerAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Icon-only player controls name themselves on hover without moving anything around them. */
@OptIn(ExperimentalTestApi::class)
class PlayerControlLabelsTest {

    private val names = listOf("Next episode", "Switch stream", "Chapters", "Subtitles and sound", "Speed and picture")
    private val opening = listOf(OverlayChapter("Opening", 0L), OverlayChapter("Middle", 300_000L))

    private fun player(formFactor: FormFactor, width: Int, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = width, height = 720) {
        setContent {
            KobappTheme(formFactor = formFactor) {
                PlayerOverlay(
                    title = "Film",
                    isPlaying = true,
                    pictureShown = true,
                    position = MutableStateFlow(0L),
                    durationMs = 600_000L,
                    onPlayPause = {},
                    onSeek = {},
                    onBack = {},
                    onToggleFullscreen = {},
                    chapters = opening,
                    subtitleTracks = listOf(TrackInfo("en", "English")),
                    actions = listOf(
                        PlayerAction("next", "Next episode", Lucide.SkipForward, {}),
                        PlayerAction("stream", "Switch stream", Lucide.ArrowLeftRight, {}),
                    ),
                )
            }
        }
        waitForIdle()
        revealControls(formFactor)
        test()
    }

    private fun DesktopComposeUiTest.labelsShowing(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun DesktopComposeUiTest.widthOf(name: String) = onNodeWithContentDescription(name).getBoundsInRoot().let { it.right - it.left }

    private fun DesktopComposeUiTest.hover(node: SemanticsNodeInteraction) {
        node.performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(HoverLabelDelayMs + 100)
        waitForIdle()
    }

    @Test
    fun `a mouse or a thumb gets words on every button too, as long as they fit`() {
        for ((formFactor, width) in listOf(FormFactor.Desktop to 1280, FormFactor.Desktop to 1000, FormFactor.Phone to 915)) player(formFactor, width) {
            for (name in names) assertTrue(widthOf(name) > 90.dp, "$formFactor $width: $name is ${widthOf(name)} wide: no word on it")
        }
    }

    @Test
    fun `hovering an icon names it, and the row stays put`() = player(FormFactor.Desktop, 600) {
        for (name in listOf("Subtitles and sound", "Speed and picture", "Fullscreen")) {
            val control = onNodeWithContentDescription(name)
            val before = onNodeWithContentDescription("Fullscreen").getBoundsInRoot()
            assertEquals(0, labelsShowing(name), "$name labelled before hover")
            hover(control)
            assertEquals(1, labelsShowing(name), "$name not labelled on hover")
            assertEquals(before, onNodeWithContentDescription("Fullscreen").getBoundsInRoot(), "$name's label moved the row")
            onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(300f, 200f)) }
            mainClock.advanceTimeBy(HoverLabelDelayMs + 100)
            waitForIdle()
            assertEquals(0, labelsShowing(name), "$name label outlived the hover")
        }
    }

    @Test
    fun `every button of a TV has its word while the row fits, and turns to icons together when it does not`() {
        player(FormFactor.TV, 1280) {
            for (name in names) assertTrue(widthOf(name) > 90.dp, "$name is ${widthOf(name)} wide: no word on it")
        }
        player(FormFactor.TV, 700) {
            onNodeWithContentDescription("Chapters").requestFocus()
            mainClock.advanceTimeBy(500)
            waitForIdle()
            for (name in names - "Chapters") assertTrue(widthOf(name) < 50.dp, "$name kept its word: ${widthOf(name)}")
            val open = widthOf("Chapters")
            assertTrue(open > 150.dp, "the focused icon did not open: $open")

            val end = onNodeWithContentDescription("Speed and picture").getBoundsInRoot().right
            onNodeWithContentDescription("Next episode").requestFocus()
            mainClock.advanceTimeBy(500)
            waitForIdle()
            assertEquals(open, widthOf("Next episode"))
            assertTrue(widthOf("Chapters") < 50.dp, "Chapters stayed open after focus left it")
            assertEquals(end, onNodeWithContentDescription("Speed and picture").getBoundsInRoot().right, "the end of the row moved")
        }
    }
}
