package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscMenusTest {

    @Test
    fun aDiscsClockCountsOnlyInsideItsTitle() {
        val film = 5_400_000L
        assertEquals(0, discTimeMs(0, film))
        assertEquals(film, discTimeMs(film, film))
        assertNull(discTimeMs(513_300_000, film))
        assertNull(discTimeMs(-1, film))
        assertNull(discTimeMs(513_300_000, 0))
    }

    @Test
    fun aPointOfThePictureFallsInTheWindowThatShowsPartOfIt() {
        assertEquals(640 to 360, windowPoint(0.5f, 0.5f, 1280, 720, WholePicture))
        assertEquals(500 to 100, windowPoint(0.5f, 0.3f, 1000, 600, PictureCrop(0.0, 0.2, 1.0, 0.6)))
    }
}
