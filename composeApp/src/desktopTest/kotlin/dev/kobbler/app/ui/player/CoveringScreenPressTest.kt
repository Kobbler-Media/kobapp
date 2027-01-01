package dev.kobbler.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CoveringScreenPressTest {
    private val starting = GlobalPlayerState().apply {
        beginPreparing(id = "/movies/m1", newTitle = "Arrival", newSubtitle = null, newPosterUrl = null)
    }

    private val screens = mapOf<String, @Composable (() -> Unit) -> Unit>(
        "Cancel" to { press -> StartScreen(starting, buffered = 0f, inert = false, offerButtons = true, onCancel = press, onChooseStream = {}) },
        "Back" to { press -> PlaybackErrorPanel(title = "Couldn't play this", reason = "It broke", details = "trace", onBack = press) },
    )

    @Test
    fun `a finger that trembles still presses the button, and nothing underneath is reached`() {
        for ((label, screen) in screens) runUiTest {
            var pressed = 0
            var underneath = 0
            setContent {
                KobappTheme(formFactor = FormFactor.Phone) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().clickable { underneath++ })
                        screen { pressed++ }
                    }
                }
            }
            onAllNodes(hasText(label) or hasContentDescription(label)).onFirst().performTouchInput {
                down(center)
                moveBy(Offset(2f, 1f))
                up()
            }
            onRoot().performTouchInput {
                down(Offset(centerX, 20f))
                up()
            }
            waitForIdle()
            assertEquals(1 to 0, pressed to underneath, label)
        }
    }
}
