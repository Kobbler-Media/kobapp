package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobplayer.TrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PhoneSoundMenuTest {

    @Test
    fun `a short list of sounds starts level with a long list of subtitles`() {
        for (find in listOf(null, {})) runUiTest(width = 844, height = 390) {
            setContent {
                KobappTheme(formFactor = FormFactor.Phone) {
                    PlayerOverlay(
                        title = "Film",
                        isPlaying = false,
                        pictureShown = true,
                        position = MutableStateFlow(0L),
                        durationMs = 600_000L,
                        onPlayPause = {},
                        onSeek = {},
                        onBack = {},
                        subtitleTracks = List(12) { TrackInfo("s$it", "Subtitle $it") },
                        audioTracks = listOf(TrackInfo("en", "English"), TrackInfo("c", "Commentary")),
                        onFindSubtitles = find,
                    )
                }
            }
            waitForIdle()
            revealControls(FormFactor.Phone)
            onNodeWithContentDescription("Subtitles and sound").performClick()
            waitForIdle()

            val sound = onNodeWithText("Sound").fetchSemanticsNode().boundsInRoot
            assertEquals(onNodeWithText("Subtitles").fetchSemanticsNode().boundsInRoot.center.y, sound.center.y)
            val first = listOf("English", "Commentary").minOf { onNode(hasClickAction() and hasText(it)).fetchSemanticsNode().boundsInRoot.top }
            assertTrue(first - sound.bottom <= 16f, "${first - sound.bottom}dp between the heading and the first sound")
        }
    }
}
