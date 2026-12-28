package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import kotlin.test.Test
import kotlin.test.assertTrue

/** The controls are as tall on a big window as on a small one, so the shade behind them is too. */
@OptIn(ExperimentalTestApi::class)
class PlayerScrimTest {

    private fun check(formFactor: FormFactor, width: Int, height: Int, clear: IntRange) =
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = width, height = height) {
                setContent {
                    ScenePlayer(Scene.Film, sceneState(Scene.Film), stub.url, formFactor) { Box(it.background(Color.White)) }
                }
                waitForIdle()
                revealControls(formFactor)
                val bar = onNodeWithContentDescription("Seek").fetchSemanticsNode().boundsInRoot
                val pixels = onRoot().captureToImage().toPixelMap()
                val column = width * 2 / 5
                val dimmed = clear.filter { pixels[column, it].red < 0.97f }
                assertTrue(dimmed.isEmpty(), "$formFactor ${width}x$height: the picture is dimmed at $dimmed")
                val behindBar = pixels[width - 4, bar.center.y.toInt()].red
                assertTrue(behindBar < 0.4f, "$formFactor ${width}x$height: too light behind the bar, $behindBar")
                val shade = pixels[width - 4, bar.center.y.toInt()]
                assertTrue(shade.red - shade.blue < 0.004f, "$formFactor ${width}x$height: the shade is coloured, $shade")
            }
        }

    @Test
    fun `the shade stays by the controls`() {
        check(FormFactor.Desktop, 1920, 1080, 140..760)
        check(FormFactor.Desktop, 1280, 720, 140..400)
        check(FormFactor.TV, 960, 540, 0..240)
        check(FormFactor.Phone, 844, 390, 125..170)
    }
}
