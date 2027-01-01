package dev.kobbler.app.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeroTintTest {

    private val bg = Color(0xFF161310)

    private fun assertRgb(expected: Triple<Int, Int, Int>, actual: Color) {
        val (r, g, b) = expected
        val off = listOf(r - actual.red * 255, g - actual.green * 255, b - actual.blue * 255)
        assertTrue(off.all { abs(it) <= 1f }, "expected $expected, was ${listOf(actual.red, actual.green, actual.blue).map { it * 255 }}")
    }

    @Test
    fun `the colours are the web's, mixed channel by channel`() {
        val blue = heroTint(Color(20, 60, 220), bg)
        assertRgb(Triple(29, 45, 114), blue.tint)
        assertRgb(Triple(25, 29, 55), blue.foot)
        val pale = heroTint(Color(240, 230, 200), bg)
        assertRgb(Triple(128, 122, 105), pale.tint)
        assertRgb(Triple(64, 60, 52), pale.foot)
    }

    @Test
    fun `a page without a picture stays the background's colour`() {
        val none = heroTint(Color.Unspecified, bg)
        assertEquals(bg, none.tint)
        assertRgb(Triple(22, 19, 16), none.foot)
    }
}
