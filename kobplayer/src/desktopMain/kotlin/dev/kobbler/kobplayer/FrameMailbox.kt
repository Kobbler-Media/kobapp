package dev.kobbler.kobplayer

// VLC draws into one frame, the renderer holds one front and one pending, and one more lets
// a frame the GPU may still be sampling rest before VLC draws into it again.
internal const val FrameSlots = 4

internal class FrameMailbox(private val slotCount: Int) {
    private val drawing = BooleanArray(slotCount)
    private var pending = NONE
    private var front = NONE
    private var last = NONE

    /** Counts frames promoted to the front: a reader tells a new frame from a redraw by it. */
    var frontSerial = 0L
        @Synchronized get
        private set

    @Synchronized
    fun lock(): Int {
        val slot = (1..slotCount).map { (last + it).mod(slotCount) }.first { !drawing[it] && it != pending && it != front }
        drawing[slot] = true
        last = slot
        return slot
    }

    @Synchronized
    fun unlock(slot: Int) {
        drawing[slot] = false
    }

    @Synchronized
    fun publish(slot: Int) {
        pending = slot
    }

    @Synchronized
    fun acquire(): Int? {
        if (pending != NONE) {
            front = pending
            pending = NONE
            frontSerial++
        }
        return front.takeIf { it != NONE }
    }

    @Synchronized
    fun clear() {
        pending = NONE
        front = NONE
    }

    private companion object {
        const val NONE = -1
    }
}
