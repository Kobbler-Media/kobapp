package dev.kobbler.kobplayer

import java.lang.foreign.Arena
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandles
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

internal interface PlayerListener {
    fun mediaChanged()
    fun stopping(reason: Int)
    fun stateChanged(state: Int)
    fun buffering(fraction: Float)
    fun pausable(canPause: Boolean)
    fun position(timeUs: Long, position: Double)
    fun length(lengthUs: Long)
    fun tracksChanged()
    fun titlesChanged()
    fun outputsChanged(count: Int)
}

internal const val StoppingReasonEos = 1

/**
 * The libvlc_media_player_cbs every player is made with. Called on libVLC's own threads, with
 * the player locked: nothing here may call back into it.
 */
@Suppress("unused", "UNUSED_PARAMETER")
internal object PlayerCallbacks {
    private val listeners = ConcurrentHashMap<Long, PlayerListener>()
    private val ids = AtomicLong()

    /** The opaque to make a player with, telling [listener] what it does. */
    fun register(listener: PlayerListener): MemorySegment {
        val id = ids.incrementAndGet()
        listeners[id] = listener
        return MemorySegment.ofAddress(id)
    }

    fun unregister(opaque: MemorySegment) {
        listeners.remove(opaque.address())
    }

    private inline fun on(opaque: MemorySegment, block: PlayerListener.() -> Unit) = guarded {
        listeners[opaque.address()]?.block()
    }

    private fun mediaChanged(opaque: MemorySegment, media: MemorySegment) = on(opaque) { mediaChanged() }
    private fun mediaStopping(opaque: MemorySegment, media: MemorySegment, reason: Int) = on(opaque) { stopping(reason) }
    private fun stateChanged(opaque: MemorySegment, state: Int) = on(opaque) { stateChanged(state) }
    private fun bufferingChanged(opaque: MemorySegment, buffering: Float) = on(opaque) { buffering(buffering) }
    private fun capabilitiesChanged(opaque: MemorySegment, old: Int, new: Int) = on(opaque) { pausable(new and CapabilityPause != 0) }
    private fun positionChanged(opaque: MemorySegment, time: Long, position: Double) = on(opaque) { position(time, position) }
    private fun lengthChanged(opaque: MemorySegment, length: Long) = on(opaque) { length(length) }
    private fun trackListChanged(opaque: MemorySegment, action: Int, type: Int, id: MemorySegment) = on(opaque) {
        if (action != ListActionRemoved) tracksChanged()
    }
    private fun trackSelectionChanged(opaque: MemorySegment, type: Int, unselected: MemorySegment, selected: MemorySegment) =
        on(opaque) { tracksChanged() }

    private fun titlesChanged(opaque: MemorySegment) = on(opaque) { titlesChanged() }
    private fun titleSelected(opaque: MemorySegment, title: MemorySegment, index: Int) = on(opaque) { titlesChanged() }

    private fun voutChanged(opaque: MemorySegment, count: Int) = on(opaque) { outputsChanged(count) }

    // struct libvlc_media_player_cbs: a uint32_t version, then one function pointer per
    // callback in the header's order (on_media_changed is 0); the ones left NULL are not called.
    val struct: MemorySegment = Arena.global().allocate(8L + Slots * ADDRESS.byteSize(), ADDRESS.byteAlignment()).apply {
        val lookup = MethodHandles.lookup()
        fun slot(index: Int, name: String, vararg args: MemoryLayout) =
            set(ADDRESS, 8L + index * ADDRESS.byteSize(), upcall(lookup, this@PlayerCallbacks, name, null, ADDRESS, *args))
        set(JAVA_INT, 0, 0)
        slot(0, "mediaChanged", ADDRESS)
        slot(1, "mediaStopping", ADDRESS, JAVA_INT)
        slot(2, "stateChanged", JAVA_INT)
        slot(3, "bufferingChanged", JAVA_FLOAT)
        slot(5, "capabilitiesChanged", JAVA_INT, JAVA_INT)
        slot(6, "positionChanged", JAVA_LONG, JAVA_DOUBLE)
        slot(7, "lengthChanged", JAVA_LONG)
        slot(8, "trackListChanged", JAVA_INT, JAVA_INT, ADDRESS)
        slot(9, "trackSelectionChanged", JAVA_INT, ADDRESS, ADDRESS)
        slot(12, "titlesChanged")
        slot(13, "titleSelected", ADDRESS, JAVA_INT)
        slot(23, "voutChanged", JAVA_INT)
    }

    private const val Slots = 28
    private const val CapabilityPause = 0x02
    private const val ListActionRemoved = 1
}
