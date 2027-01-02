package dev.kobbler.app.ui.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobplayer.TrackInfo
import dev.kobbler.kobplayer.ui.LiveStanding
import dev.kobbler.kobplayer.ui.PlayerAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PausedNoteTest {

    private val standings = mapOf(
        "a film" to null,
        "the live edge" to LiveStanding(behind = null, onGoLive = {}),
        "behind live" to LiveStanding(behind = "2 min", onGoLive = {}),
        "live gone to a recording" to LiveStanding(behind = null, onGoLive = {}, edgeTaken = true),
    )

    @Test
    fun `pausing on a TV moves no button, however full the row`() = runUiTest(width = 960, height = 540) {
        var paused by mutableStateOf(false)
        var live by mutableStateOf<LiveStanding?>(null)
        var extra by mutableStateOf(0)
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                PlayerOverlay(
                    title = "Film",
                    isPlaying = false,
                    paused = paused,
                    pictureShown = true,
                    position = MutableStateFlow(0L),
                    durationMs = 600_000L,
                    live = live,
                    onPlayPause = {},
                    onSeek = {},
                    onBack = {},
                    subtitleTracks = listOf(TrackInfo("en", "English")),
                    actions = List(extra) { PlayerAction("extra$it", "Extra $it", Icons.Outlined.Info, onClick = {}) },
                )
            }
        }
        waitForIdle()
        revealControls(FormFactor.TV)

        for ((name, standing) in standings) for (count in 0..8) {
            live = standing
            extra = count
            paused = false
            val playing = buttons(count)
            onNodeWithText("Paused").assertDoesNotExist()
            paused = true
            assertEquals(playing, buttons(count), "$name with $count more buttons")
            onNodeWithText("Paused").assertIsDisplayed()
        }
    }

    private fun ComposeUiTest.buttons(extra: Int): List<Rect> {
        waitForIdle()
        return (listOf("Subtitles and sound") + List(extra) { "Extra $it" })
            .map { onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
    }
}
