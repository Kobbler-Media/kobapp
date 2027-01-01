package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import dev.kobbler.app.runUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WebColoursTest {

    @Test
    fun `a mix is the one CSS makes`() = assertEquals(Color(0xFF326419), mixRgb(Color.Black, Color(0xFF64C832), 0.5f))

    @Test
    fun `a long fade between near colours has no bands`() = runUiTest(width = 64, height = 400) {
        setContent { Box(Modifier.fillMaxSize().drawBehind { fade(Brush.verticalGradient(listOf(Color(0xFF301410), Color(0xFF24211B)))) }) }
        val pixels = onRoot().captureToImage().toPixelMap()
        val even = (0 until 400).count { y -> (0 until 64).all { x -> pixels[x, y] == pixels[0, y] } }
        assertTrue(even < 200, "$even of 400 rows are one flat colour")
    }
}
