package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test

/** Subtitles from inside the file, when the player puts its pictures straight on the screen. */
@OptIn(ExperimentalTestApi::class)
class PlayerSubtitleOverlayTest {

    @Test
    fun `the player's current subtitle is drawn over the picture and cleared after`() = runUiTest {
        val text = MutableStateFlow<String?>(null)
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                PlayerSubtitleOverlay(text = text, formFactor = FormFactor.TV)
            }
        }
        onNodeWithText("Hold the door").assertDoesNotExist()
        text.value = "Hold the door\nHold it!"
        waitForIdle()
        onNodeWithText("Hold the door").assertExists()
        onNodeWithText("Hold it!").assertExists()
        text.value = null
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithText("Hold the door").assertDoesNotExist()
    }
}
