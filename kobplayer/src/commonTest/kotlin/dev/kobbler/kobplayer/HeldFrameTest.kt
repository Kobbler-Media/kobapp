package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeldFrameTest {

    @Test
    fun aCopyTakenOnLeavingStandsInForTheSurfaceLostWhileAway() {
        val held = HeldFrame<String>()
        held.copied("paused")
        assertEquals("paused", held.surfaceLost())
        assertEquals("paused", held.shown)
    }

    @Test
    fun aCopyTheSurfaceOutlivedIsGoneOnceTheAppIsBack() {
        val held = HeldFrame<String>()
        held.copied("paused")
        held.appReturned()
        assertNull(held.surfaceLost())
    }

    @Test
    fun aFrameStandingInStaysThroughTheReturnUntilThePictureIsBack() {
        val held = HeldFrame<String>()
        held.copied("paused")
        held.surfaceLost()
        held.appReturned()
        assertEquals("paused", held.shown)
        held.released()
        assertNull(held.shown)
        assertNull(held.surfaceLost())
    }

    @Test
    fun leavingAgainWithTheFrameStillUpKeepsIt() {
        listOf("blank", null).forEach { second ->
            val held = HeldFrame<String>()
            held.copied("paused")
            held.surfaceLost()
            held.appReturned()
            held.copied(second)
            assertEquals("paused", held.surfaceLost())
        }
    }

    @Test
    fun aFailedCopyLeavesNothingToStandIn() {
        val held = HeldFrame<String>()
        held.copied("earlier")
        held.copied(null)
        assertNull(held.surfaceLost())
    }
}
