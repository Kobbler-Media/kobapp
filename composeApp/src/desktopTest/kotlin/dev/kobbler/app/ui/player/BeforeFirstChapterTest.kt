package dev.kobbler.app.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobplayer.ui.OverlayChapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test

/** Some films mark one chapter only, their credits, and nothing before it has a name. */
@OptIn(ExperimentalTestApi::class)
class BeforeFirstChapterTest {

    private fun film(formFactor: FormFactor, positionMs: Long = 535_000L, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = 1280, height = 720) {
        setContent {
            KobappTheme(formFactor = formFactor) {
                PlayerOverlay(
                    title = "Film",
                    isPlaying = true,
                    pictureShown = true,
                    position = MutableStateFlow(positionMs),
                    durationMs = 600_000L,
                    onPlayPause = {},
                    onSeek = {},
                    onBack = {},
                    chapters = listOf(OverlayChapter("Credits", 540_000L)),
                )
            }
        }
        waitForIdle()
        revealControls(formFactor)
        test()
    }

    private val DesktopComposeUiTest.bar get() = onNodeWithContentDescription("Seek")

    @Test
    fun `dragging back out of the credits drops their name`() = film(FormFactor.Phone) {
        bar.performTouchInput {
            down(Offset(width * 0.5f, centerY))
            moveTo(Offset(width * 0.7f, centerY))
            moveTo(Offset(width * 0.95f, centerY))
        }
        waitForIdle()
        onNodeWithText("Credits").assertExists()
        bar.performTouchInput { moveTo(Offset(width * 0.5f, centerY)) }
        waitForIdle()
        onAllNodesWithText("5:00").assertCountEquals(2)
        onNodeWithText("Credits").assertDoesNotExist()
        bar.performTouchInput { up() }
    }

    @Test
    fun `pointing back out of the credits drops their name`() = film(FormFactor.Desktop) {
        bar.performMouseInput { moveTo(Offset(width * 0.95f, centerY)) }
        waitForIdle()
        onNodeWithText("Credits").assertExists()
        bar.performMouseInput { moveTo(Offset(width * 0.5f, centerY)) }
        waitForIdle()
        onNodeWithText("Credits").assertDoesNotExist()
    }

    @Test
    fun `stepping back out of the credits with a remote drops their name`() = film(FormFactor.TV) {
        mainClock.autoAdvance = false
        bar.requestFocus()
        bar.performKeyInput { pressKey(Key.DirectionRight) }
        mainClock.advanceTimeByFrame()
        onNodeWithText("Credits").assertExists()
        bar.performKeyInput { pressKey(Key.DirectionLeft) }
        mainClock.advanceTimeByFrame()
        onNodeWithText("Credits").assertDoesNotExist()
    }

    @Test
    fun `the chapter strip calls no chapter playing before the first`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop, FormFactor.TV)) for ((positionMs, playing) in listOf(60_000L to false, 550_000L to true)) {
            film(formFactor, positionMs) {
                onNodeWithContentDescription("Chapters").performClick()
                waitForIdle()
                onNodeWithText("Credits", useUnmergedTree = true).assertExists()
                onNodeWithText("Playing", useUnmergedTree = true).run { if (playing) assertExists() else assertDoesNotExist() }
            }
        }
    }
}
