package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FocusRingTest {

    // Android focuses a new window's first control by itself, just as the dialog asks for its own.
    @Test
    fun `a control that gains and loses focus within a frame keeps no ring`() = runUiTest(width = 200, height = 200) {
        val (first, second) = List(2) { FocusRequester() }
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                Column(Modifier.background(Color.Black).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    for (requester in listOf(first, second)) {
                        Box(Modifier.focusRequester(requester).tvAutoGlow(cornerRadiusDp = 0f, scale = TvFocusScale.None).focusable().size(40.dp))
                    }
                }
            }
        }
        runOnIdle {
            first.requestFocus()
            second.requestFocus()
        }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        val pixels = onRoot().captureToImage().toPixelMap()
        val ringed = listOf(20, 80).map { top -> pixels[40, top - 1].red > 0.5f }
        assertEquals(listOf(false, true), ringed)
    }
}
