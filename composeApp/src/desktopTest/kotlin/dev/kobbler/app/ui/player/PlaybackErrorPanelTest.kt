package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.performAction
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MIN_BUTTON_PX = 40f

/**
 * A failure leads with what happened in a sentence and what can be done about it; the
 * trace is one press away, for reports. On a TV the remote starts on the way forward.
 */
@OptIn(ExperimentalTestApi::class)
class PlaybackErrorPanelTest {

    private val trace = buildString {
        appendLine("Playback failed")
        appendLine()
        appendLine("Show: Everybody Loves Raymond")
        appendLine("Tried 1 of 7 stream options")
        appendLine()
        append("Exception: Stream stopped at 0s of 1366s")
        repeat(40) { append("\n\tat dev.kobbler.kobplayer.AndroidPlayer.frame$it(AndroidPlayer.kt:$it)") }
    }

    private fun SemanticsNodeInteractionsProvider.button(label: String) = onNode(hasClickAction() and hasText(label))

    @Test
    fun `the reason leads, the trace waits behind details, and Want asks for a download`() = runUiTest {
        var wanted = 0
        var tried = 0
        var chose = 0
        setContent {
            Box(Modifier.size(1280.dp, 720.dp)) {
                KobappTheme(formFactor = FormFactor.TV) {
                    PlaybackErrorPanel(
                        title = "Couldn't play this",
                        reason = "None of the 3 streams we tried would play.",
                        details = "Playback failed\n\nApiException: boom\n\tat Somewhere.kt:1",
                        onBack = {},
                        want = WantAction { wanted++ },
                        onTryAnother = { tried++ },
                        onChooseStream = { chose++ },
                    )
                }
            }
        }

        onNodeWithText("None of the 3 streams we tried would play.").assertIsDisplayed()
        onAllNodesWithText("at Somewhere.kt", substring = true).assertCountEquals(0)

        performAction("Details")
        onNodeWithText("at Somewhere.kt", substring = true).assertIsDisplayed()

        performAction("Want")
        waitUntil(timeoutMillis = UiTimeoutMs) { wanted == 1 }

        performAction("Choose another stream")
        performAction("Try another stream")
        assertEquals(1 to 1, tried to chose)
    }

    @Test
    fun `a remote starts on Try again, or on Back when there is nothing to retry`() {
        for (retry in listOf(true, false)) runUiTest {
            setContent {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.TV) {
                        PlaybackErrorPanel(
                            title = "Couldn't play this",
                            reason = "The player couldn't open the stream.",
                            details = trace,
                            onBack = {},
                            onRetry = if (retry) ({}) else null,
                        )
                    }
                }
            }
            waitForIdle()
            if (retry) button("Try again").assertIsFocused() else onNodeWithContentDescription("Back").assertIsFocused()
        }
    }

    private data class Screen(val name: String, val formFactor: FormFactor, val width: Dp, val height: Dp)

    @Test
    fun `the buttons stay on one line on screen with the trace open`() {
        val screens = listOf(
            Screen("tv with overscan", FormFactor.TV, 900.dp, 480.dp),
            Screen("small phone portrait", FormFactor.Phone, 360.dp, 600.dp),
            Screen("phone landscape", FormFactor.Phone, 640.dp, 320.dp),
        )
        for (screen in screens) runUiTest {
            setContent {
                Box(Modifier.size(screen.width, screen.height).testTag("screen")) {
                    KobappTheme(formFactor = screen.formFactor) {
                        PlaybackErrorPanel(
                            title = "Couldn't play this",
                            reason = "That stream wouldn't play.",
                            details = trace,
                            onBack = {},
                            onRetry = {},
                            want = WantAction {},
                            onTryAnother = {},
                            onChooseStream = {},
                        )
                    }
                }
            }
            performAction("Details")

            val visible = onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
            val back = onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
            assertTrue(back.left < visible.width / 8 && back.top < visible.height / 8, "${screen.name}: Back is at $back, not in the top corner")
            val shown = (listOf("Try another stream", "Choose another stream", "Want", "Hide details", "More")).filter { onAllNodesWithContentDescription(it).fetchSemanticsNodes().isNotEmpty() }
            val bounds = shown.associateWith { onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot } +
                ("Try again" to button("Try again").fetchSemanticsNode().boundsInRoot)
            for ((label, b) in bounds) {
                assertTrue(b.height >= MIN_BUTTON_PX, "${screen.name}: \"$label\" was squeezed to ${b.height}px")
                assertTrue(
                    b.top >= visible.top && b.bottom <= visible.bottom && b.left >= visible.left && b.right <= visible.right,
                    "${screen.name}: \"$label\" at $b is outside the screen $visible",
                )
            }
            val line = shown.map(bounds::getValue)
            assertTrue(line.maxOf { it.top } < line.minOf { it.bottom }, "${screen.name}: more than one line of buttons: $bounds")
        }
    }

    /** Set KOBAPP_SHOT_DIR to keep what this renders. */
    @Test
    fun `the panel dims the frame it sits over`() {
        val shots = listOf(
            Triple("phone", FormFactor.Phone, Pair(412, 892)),
            Triple("tv", FormFactor.TV, Pair(960, 540)),
        )
        for ((name, formFactor, size) in shots) {
            val scale = 2f
            runUiTest(width = (size.first * scale).toInt(), height = (size.second * scale).toInt()) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(scale)) {
                        KobappTheme(formFactor = formFactor) {
                            Box(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.linearGradient(listOf(Color(0xFF2B6CB0), Color(0xFFE8A33D), Color(0xFF1C4532))),
                                    ),
                                )
                                PlaybackErrorPanel(
                                    title = "Couldn't play this",
                                    name = "Project Hail Mary",
                                    reason = "Playback stalled. Try again, or check the file for damage.",
                                    details = trace,
                                    onBack = {},
                                    onRetry = {},
                                    reportStatus = ReportStatus.Sent,
                                )
                            }
                        }
                    }
                }
                waitForIdle()
                val image = onRoot().captureToImage()
                val corner = image.toPixelMap()[4, 4]
                assertTrue(corner.red + corner.green + corner.blue < 1.2f, "$name: the frame behind is not dimmed: $corner")
                System.getenv("KOBAPP_SHOT_DIR")?.let { dir ->
                    File(dir).mkdirs()
                    ImageIO.write(image.toAwtImage(), "png", File(dir, "error-panel-$name.png"))
                }
            }
        }
    }
}
