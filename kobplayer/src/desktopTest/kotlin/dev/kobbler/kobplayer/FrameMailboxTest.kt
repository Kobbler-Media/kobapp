package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class FrameMailboxTest {

    @Test
    fun rendererGetsNewestFrameAndSkipsStaleOnes() {
        val box = FrameMailbox(FrameSlots)
        val a = box.lock().also(box::publish).also(box::unlock)
        val b = box.lock().also(box::publish).also(box::unlock)
        assertNotEquals(a, b)
        assertEquals(b, box.acquire())
    }

    @Test
    fun rendererKeepsShowingFrontWhenNothingNewArrived() {
        val box = FrameMailbox(FrameSlots)
        val a = box.lock().also(box::publish).also(box::unlock)
        assertEquals(a, box.acquire())
        assertEquals(a, box.acquire())
    }

    @Test
    fun vlcNeverDrawsIntoAFrameTheRendererMayStillRead() {
        val box = FrameMailbox(FrameSlots)
        val front = box.lock().also(box::publish).also(box::unlock)
        box.acquire()
        val pending = box.lock().also(box::publish).also(box::unlock)
        repeat(FrameSlots * 2) {
            val slot = box.lock()
            assertNotEquals(front, slot)
            assertNotEquals(pending, slot)
            box.unlock(slot)
        }
    }

    // The GPU can still be sampling the frame the renderer just let go of: it is the last
    // one VLC draws into again.
    @Test
    fun vlcDrawsIntoTheFrameFreedLongestAgo() {
        val box = FrameMailbox(FrameSlots)
        val first = box.lock().also(box::publish).also(box::unlock)
        box.acquire()
        box.lock().also(box::publish).also(box::unlock)
        box.acquire()
        val next = box.lock()
        assertNotEquals(first, next)
    }

    @Test
    fun clearedMailboxShowsNothingUntilTheNextFrame() {
        val box = FrameMailbox(FrameSlots)
        box.lock().also(box::publish).also(box::unlock)
        box.acquire()
        box.clear()
        assertNull(box.acquire())
        val next = box.lock().also(box::publish)
        assertEquals(next, box.acquire())
    }
}
