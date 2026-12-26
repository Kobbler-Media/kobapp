package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntSize
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ThumbnailPreviewTest {

    private fun check(formFactor: FormFactor, frame: IntSize, expected: IntSize) = runUiTest {
        val cue = ThumbnailCue(0, 5_000, "http://127.0.0.1:1/sprite.jpg", 0, 0, frame.width, frame.height)
        setContent {
            KobappTheme(formFactor = formFactor) {
                Box(Modifier.wrapContentSize().testTag("preview").background(Color.Black)) {
                    ThumbnailPreview(cues = listOf(cue), durationMs = 5_000, seekFraction = 0f)
                }
            }
        }
        waitForIdle()
        val image = onNodeWithTag("preview").captureToImage()
        assertEquals(expected, IntSize(image.width, image.height), "$formFactor, a $frame frame")
        val pixels = image.toPixelMap()
        val outlined = (0 until image.width).any { pixels[it, 0] != Color.Black } || (0 until image.height).any { pixels[0, it] != Color.Black }
        assertTrue(!outlined, "$formFactor: an outline is drawn on the picture")
    }

    @Test
    fun `the picture is big, has no outline and fits over the bar whatever its shape`() {
        check(FormFactor.Desktop, IntSize(320, 180), IntSize(360, 203))
        check(FormFactor.TV, IntSize(320, 180), IntSize(360, 203))
        check(FormFactor.Phone, IntSize(320, 180), IntSize(300, 169))
        check(FormFactor.TV, IntSize(320, 640), IntSize(120, 240))
    }
}
