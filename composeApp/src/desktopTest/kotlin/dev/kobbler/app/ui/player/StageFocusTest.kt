package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.data.StreamQuality
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.StreamOptionsOverlay
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.walkWithRemote
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where a remote starts on what covers a title page, and that it comes to every control there. */
@OptIn(ExperimentalTestApi::class)
class StageFocusTest {

    private val moves = mapOf(
        Key.DirectionUp to FocusDirection.Up, Key.DirectionDown to FocusDirection.Down, Key.DirectionLeft to FocusDirection.Left, Key.DirectionRight to FocusDirection.Right,
    )

    private class Stage(val name: String, val startsOn: String, val controls: Set<String>, val content: @Composable () -> Unit)

    private fun option(n: Int) = StreamOption(
        id = "o$n", releaseTitle = "Release.$n", size = 9_000_000_000, indexer = "x", releaseKey = "k$n", quality = StreamQuality("1080p", "H.264", null, null),
        qualityJson = null, totalScore = 0.9, debridProvider = "rd", debridProviderId = "rd", cached = true, sourceType = "torrent", fileId = null, publishDate = null,
    )

    private val finding = GlobalPlayerState().apply {
        beginPreparing(id = "x", newTitle = "Slow Horses", newSubtitle = "S1 E1", newPosterUrl = "", newBackdropUrl = null, note = "Finding a stream…")
        onChooseRelease = {}
        onSwitchStream = {}
    }

    private val stages = listOf(
        Stage("a failure with ways on", "Try again", setOf("Back", "Try again", "Choose another stream", "Want", "More")) {
            PlaybackErrorPanel(
                title = "Couldn't play this", reason = "It would not play.", details = "trace", onBack = {}, onRetry = {}, want = WantAction {}, onTryAnother = {}, onChooseStream = {},
            )
        },
        Stage("a failure with no way on", "Back", setOf("Back", "Details")) {
            PlaybackErrorPanel(title = "Couldn't play this", reason = "It would not play.", details = "trace", onBack = {}, onRetry = null)
        },
        Stage("the list of streams", "Release.1", setOf("Release.1", "Release.2", "Release.3", "Report bad copy")) {
            StreamOptionsOverlay(options = (1..3).map(::option), errors = emptyList(), loading = false, onSelect = {}, onReports = {}, onDismiss = {})
        },
        Stage("a start", CHOOSE_STREAM, setOf("Cancel", CHOOSE_STREAM)) {
            FullscreenVideoPlayer(
                player = FakePlayer(), state = finding, api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), formFactor = FormFactor.TV,
                onBack = {}, isFullscreen = true, videoSurface = { }, onOpenGuide = {},
            )
        },
    )

    @Test
    fun `a remote starts on the way on and comes to every control`() {
        for (stage in stages) runUiTest(width = 960, height = 540) {
            mainClock.autoAdvance = false
            setContent {
                val focus = LocalFocusManager.current
                // The window's root does this for the whole app.
                Box(
                    Modifier.size(960.dp, 540.dp).onKeyEvent {
                        val way = moves[it.key]
                        it.type == KeyEventType.KeyDown && way != null && focus.moveFocus(way)
                    },
                ) {
                    FocusScopeHost(id = "stage", store = FocusScopeStore()) { KobappTheme(formFactor = FormFactor.TV, content = stage.content) }
                }
            }
            mainClock.advanceTimeBy(2_500)
            val start = focusedText()
            assertTrue(start?.contains(stage.startsOn) == true, "${stage.name}: starts on $start")
            val walk = walkWithRemote { key: Key ->
                onAllNodes(isRoot()).onLast().performKeyInput { pressKey(key) }
                mainClock.advanceTimeBy(400)
            }
            assertEquals(emptySet(), walk.missed, "${stage.name}: reached ${walk.reached}")
            for (control in stage.controls) assertTrue(walk.reached.any { control in it }, "${stage.name}: $control is not among ${walk.reached}")
        }
    }
}
