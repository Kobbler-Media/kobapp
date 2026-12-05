package dev.kobbler.app.ui.navigation

import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappDimens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WideDimensTest {

    private val base = KobappDimens()

    @Test
    fun everyWideCardIsHomesUpNextCard() {
        listOf(false, true).forEach { tv ->
            listOf(700, 960, 1280, 1920, 2560).forEach { w ->
                val d = wideDimens(base, w.dp, tv)
                assertEquals(d.posterWidth * 1.5f, d.wideCardWidth, "at ${w}dp tv=$tv")
            }
        }
    }

    @Test
    fun tvFitsMoreCardsAcross() {
        assertTrue(wideDimens(base, 1000.dp, tv = true).posterWidth < wideDimens(base, 1000.dp, tv = false).posterWidth)
    }

    @Test
    fun unmeasuredWidthKeepsDefaults() {
        assertEquals(base, wideDimens(base, 0.dp, tv = false))
    }
}
