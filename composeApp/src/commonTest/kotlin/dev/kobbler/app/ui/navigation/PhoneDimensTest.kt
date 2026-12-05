package dev.kobbler.app.ui.navigation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappDimens
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneDimensTest {

    private val base = KobappDimens()
    private val widths = listOf(320, 360, 392, 411, 485, 600, 800).map { it.dp }

    private fun available(screenWidth: Dp) = screenWidth - base.pageGutterPhone * 2

    // GridCells.Adaptive: floor((available + spacing) / (minSize + spacing)), min 1.
    private fun gridColumns(screenWidth: Dp) =
        maxOf(1, floor((available(screenWidth) + base.s3) / (phoneDimens(base, screenWidth).posterWidth + base.s3)).toInt())

    private fun wholeRailCards(screenWidth: Dp): Int {
        val poster = phoneDimens(base, screenWidth).posterWidth
        return floor((available(screenWidth) + PhoneRailGap) / (poster + PhoneRailGap)).toInt()
    }

    @Test
    fun everyPosterIsHomesRailPoster() {
        widths.forEach { w -> assertEquals(railPosterWidth(available(w)), phoneDimens(base, w).posterWidth, "at $w") }
    }

    @Test
    fun everyWideCardIsHomesUpNextCard() {
        widths.forEach { w ->
            assertEquals(minOf((available(w) - UpNextCardGap) * 0.62f, UpNextCardMaxWidth), phoneDimens(base, w).wideCardWidth, "at $w")
        }
    }

    @Test
    fun gridShowsAsManyColumnsAsHomeShowsWholePosters() {
        widths.forEach { w ->
            assertTrue(gridColumns(w) >= 3, "at $w")
            assertEquals(wholeRailCards(w), gridColumns(w), "at $w")
        }
    }

    @Test
    fun unmeasuredWidthKeepsDefaults() {
        assertEquals(base, phoneDimens(base, 0.dp))
    }
}
