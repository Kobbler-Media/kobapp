package dev.kobbler.kobplayer

import androidx.compose.runtime.mutableIntStateOf
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandles
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

// Raw libvlc callbacks rather than a ready-made RGB surface: that hides the chroma the
// decoder proposes and hands VLC a single buffer, so every frame was converted to RGB on
// the CPU and copied again under the renderer's feet.
internal class VlcVideoSink(
    private val onPicture: (FrameLayout) -> Unit,
) {
    val frameVersion = mutableIntStateOf(0)

    @Volatile
    var renderingEnabled = false

    private val extraFrames = AtomicInteger(0)

    @Volatile
    private var current: Binding? = null

    // A player taken over while stuck can still call back whenever it comes unstuck: its
    // pictures go to frames of its own until it is released.
    private val bindings = ConcurrentHashMap<Long, Binding>()

    private val frames: FrameSet? get() = current?.frames

    @Volatile
    private var blank = false

    private val painter = FramePainter()
    private var shown: FrameSet? = null
    private var shownFrame: DecodedFrame? = null
    private var shownSerial = -1L

    fun attach(player: MemorySegment) {
        val binding = Binding()
        bindings[player.address()] = binding
        current = binding
        VideoCallbacks.attach(player, binding)
    }

    fun detach(player: MemorySegment) {
        bindings.remove(player.address())?.let(VideoCallbacks::detach)
    }

    inner class Binding {
        @Volatile
        var frames: FrameSet? = null

        fun format(chroma: MemorySegment, width: MemorySegment, height: MemorySegment, pitches: MemorySegment, lines: MemorySegment): Int {
            val proposed = String(chroma.toArray(JAVA_BYTE), Charsets.US_ASCII).trimEnd('\u0000')
            // vmem passes {coded, visible} for each: the track list learns the visible size an
            // instant later, and a sink that asked it got the coded size whenever it won the race.
            val (w, h) = negotiatedSize(width.get(JAVA_INT, 0), height.get(JAVA_INT, 0), width.get(JAVA_INT, 4) to height.get(JAVA_INT, 4))
            val layout = FrameLayout(PixelFormat.forDecoderChroma(proposed, SkiaTextures.alpha16 != null), w, h)
            MemorySegment.copy(layout.format.fourcc.toByteArray(Charsets.US_ASCII), 0, chroma, JAVA_BYTE, 0, 4)
            width.set(JAVA_INT, 0, w)
            height.set(JAVA_INT, 0, h)
            layout.planes.forEachIndexed { i, plane ->
                pitches.setAtIndex(JAVA_INT, i.toLong(), plane.pitch)
                lines.setAtIndex(JAVA_INT, i.toLong(), plane.lines)
            }
            frames = FrameSet(layout)
            if (this === current) onPicture(layout)
            return VlcPicturePool
        }

        fun cleanup() {
            frames?.vlcReleased()
        }

        fun lock(planes: MemorySegment): MemorySegment {
            val set = frames!!
            val slot = set.mailbox.lock()
            val base = set.slots[slot].address()
            set.layout.planes.forEachIndexed { i, plane ->
                planes.setAtIndex(ADDRESS, i.toLong(), MemorySegment.ofAddress(base + plane.offset))
            }
            return MemorySegment.ofAddress(slot + 1L)
        }

        fun unlock(picture: MemorySegment) {
            frames?.mailbox?.unlock(slotOf(picture))
        }

        fun display(picture: MemorySegment) {
            if (this === current && (renderingEnabled || extraFrames.getAndUpdate { if (it > 0) it - 1 else 0 } > 0)) {
                frames?.mailbox?.publish(slotOf(picture))
                blank = false
                frameVersion.intValue++
            }
        }
    }

    fun allowFrames(count: Int) = extraFrames.set(count)

    fun clear() {
        blank = true
        frames?.mailbox?.clear()
        frameVersion.intValue++
    }

    fun draw(canvas: Canvas, dst: Rect) {
        val frame = latestFrame() ?: return
        painter.draw(canvas, frame, dst)
    }

    // Render thread only. A new picture format keeps the last picture of the old one on
    // screen until the first picture of the new one lands — no black flash on a variant
    // switch.
    fun latestFrame(): DecodedFrame? {
        if (blank) return dropShown()
        val set = frames ?: return dropShown()
        val slot = set.mailbox.acquire() ?: return if (set === shown) dropShown() else shownFrame
        val serial = set.mailbox.frontSerial
        if (set !== shown) {
            painter.forget()
            shown?.releasedByRenderer()
            set.heldByRenderer()
            shown = set
        } else if (serial == shownSerial) {
            return shownFrame
        }
        shownSerial = serial
        return DecodedFrame(set.layout, set.slots[slot]).also { shownFrame = it }
    }

    private fun dropShown(): DecodedFrame? {
        painter.forget()
        shown?.releasedByRenderer()
        shown = null
        shownFrame = null
        return null
    }

    private fun slotOf(picture: MemorySegment) = (picture.address() - 1).toInt()

    class FrameSet(val layout: FrameLayout) {
        val mailbox = FrameMailbox(VlcPicturePool + 2)
        private val arena = Arena.ofShared()
        val slots: List<MemorySegment> = List(VlcPicturePool + 2) { arena.allocate(layout.frameBytes, 64) }

        private var vlcDone = false
        private var rendererHolds = false
        private var closed = false

        @Synchronized
        fun vlcReleased() {
            vlcDone = true
            closeIfUnused()
        }

        @Synchronized
        fun heldByRenderer() {
            rendererHolds = true
        }

        @Synchronized
        fun releasedByRenderer() {
            rendererHolds = false
            closeIfUnused()
        }

        private fun closeIfUnused() {
            if (vlcDone && !rendererHolds && !closed) {
                closed = true
                arena.close()
            }
        }
    }
}

/** One set of video callbacks for every player, each told apart by the opaque it was given. */
@Suppress("unused")
private object VideoCallbacks {
    private val sinks = ConcurrentHashMap<Long, VlcVideoSink.Binding>()
    private val ids = AtomicLong()
    private val opaques = ConcurrentHashMap<VlcVideoSink.Binding, Long>()

    // PICTURE_PLANE_MAX: what VLC's pitches, lines and planes arrays hold.
    private const val Planes = 5L

    private val lookup = MethodHandles.lookup()
    private val format = upcall(lookup, this, "format", JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    private val cleanup = upcall(lookup, this, "cleanup", null, ADDRESS)
    private val lock = upcall(lookup, this, "lock", ADDRESS, ADDRESS, ADDRESS)
    private val unlock = upcall(lookup, this, "unlock", null, ADDRESS, ADDRESS, ADDRESS)
    private val display = upcall(lookup, this, "display", null, ADDRESS, ADDRESS)

    fun attach(player: MemorySegment, binding: VlcVideoSink.Binding) {
        val id = ids.incrementAndGet()
        sinks[id] = binding
        opaques[binding] = id
        LibVlc.videoSetFormatCallbacks.invoke(player, format, cleanup)
        LibVlc.videoSetCallbacks.invoke(player, lock, unlock, display, MemorySegment.ofAddress(id))
    }

    fun detach(binding: VlcVideoSink.Binding) {
        opaques.remove(binding)?.let(sinks::remove)
    }

    private fun sink(opaque: MemorySegment) = sinks[opaque.address()]

    private fun format(opaque: MemorySegment, chroma: MemorySegment, width: MemorySegment, height: MemorySegment, pitches: MemorySegment, lines: MemorySegment): Int {
        var pool = 0
        guarded {
            val binding = sinks[opaque.reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0).address()] ?: return@guarded
            pool = binding.format(
                chroma.reinterpret(4),
                width.reinterpret(8),
                height.reinterpret(8),
                pitches.reinterpret(JAVA_INT.byteSize() * Planes),
                lines.reinterpret(JAVA_INT.byteSize() * Planes),
            )
        }
        return pool
    }

    private fun cleanup(opaque: MemorySegment) = guarded { sink(opaque)?.cleanup() }

    private fun lock(opaque: MemorySegment, planes: MemorySegment): MemorySegment {
        var picture = MemorySegment.NULL
        guarded { sink(opaque)?.let { picture = it.lock(planes.reinterpret(ADDRESS.byteSize() * Planes)) } }
        return picture
    }

    private fun unlock(opaque: MemorySegment, picture: MemorySegment, planes: MemorySegment) = guarded { sink(opaque)?.unlock(picture) }

    private fun display(opaque: MemorySegment, picture: MemorySegment) = guarded { sink(opaque)?.display(picture) }
}
