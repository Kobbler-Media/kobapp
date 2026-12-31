package dev.kobbler.app.ui.navigation

import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappDimens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WideDimensTest {

    private val base = KobappDimens()

    @Test
    fun tvWideCardsAreAPosterOnItsSide() {
        listOf(960, 1280, 1920).forEach { w ->
            val d = wideDimens(base, w.dp, tv = true)
            assertEquals(d.posterWidth * 1.5f, d.wideCardWidth, "at ${w}dp")
        }
    }

    @Test
    fun desktopCardsGrowWithTheWindowUpToALimit() {
        val sizes = listOf(700, 960, 1280, 1920, 3840).map { wideDimens(base, it.dp, tv = false) }
        assertEquals(sizes.map { it.wideCardWidth }.sorted(), sizes.map { it.wideCardWidth })
        assertEquals(sizes.map { it.posterWidth }.sorted(), sizes.map { it.posterWidth })
        assertTrue(sizes.all { it.posterWidth in 132.dp..220.dp && it.wideCardWidth in 240.dp..440.dp })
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
