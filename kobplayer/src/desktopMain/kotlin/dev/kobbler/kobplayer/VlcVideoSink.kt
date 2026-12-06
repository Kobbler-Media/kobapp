package dev.kobbler.kobplayer

import androidx.compose.runtime.mutableIntStateOf
import org.jetbrains.skia.BackendTexture
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.SurfaceOrigin
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BOOLEAN
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * VLC's own GL renderer draws each picture (scaled, converted, subtitled) into a texture the
 * UI then samples in place. A GPU-decoded picture never leaves the GPU on the way.
 */
internal class VlcVideoSink(private val onSize: (Int, Int) -> Unit) {
    val frameVersion = mutableIntStateOf(0)

    @Volatile
    var renderingEnabled = false

    /** The size the UI shows the picture at, which VLC renders at. */
    @Volatile
    var reportedSize: Pair<Int, Int>? = null
        private set

    private val extraFrames = AtomicInteger(0)

    /** Frames VLC finished for showing, and the ones the UI drew; the rest were overtaken first. */
    val framesRendered = AtomicLong()
    val framesDrawn = AtomicLong()

    /** Frames the UI's GL context could not take in: it had no context current to do it with. */
    val importsFailed = AtomicLong()

    @Volatile
    private var current: Binding? = null

    // A player taken over while stuck can still call back whenever it comes unstuck: it
    // renders into frames of its own until it is released.
    private val bindings = ConcurrentHashMap<Long, Binding>()

    @Volatile
    private var blank = false

    private var shown: GlFrames? = null
    private var importedInto: DirectContext? = null
    private var shownSerial = -1L
    private var shownImage: Image? = null
    private val images = HashMap<GlFrames.Slot, Image>()

    val renderSize: Pair<Int, Int>? get() = current?.frames?.let { it.width to it.height }

    fun attach(player: MemorySegment) {
        val binding = Binding()
        bindings[player.address()] = binding
        current = binding
        VideoOutputCallbacks.attach(player, binding)
    }

    fun detach(player: MemorySegment) {
        bindings.remove(player.address())?.let(VideoOutputCallbacks::detach)
    }

    fun reportSize(width: Int, height: Int) {
        val size = width.coerceIn(1, MaxTextureSize) to height.coerceIn(1, MaxTextureSize)
        if (size == reportedSize) return
        reportedSize = size
        current?.reportSize(size)
        onSize(size.first, size.second)
    }

    inner class Binding {
        @Volatile
        var frames: GlFrames? = null
            private set

        private var gl: GlContext? = null
        private var resize: MethodHandle? = null
        private var resizeOpaque: MemorySegment = MemorySegment.NULL

        fun setup(): Boolean {
            val display = VideoGl.awaitDisplay()
            if (display == null) {
                System.err.println("kobplayer: the UI never said which EGL display it renders on; no video")
                return false
            }
            gl = GlContext.create(display, GlApi.Gles)
            return gl != null
        }

        fun cleanup() {
            val gl = gl ?: return
            if (gl.makeCurrent()) {
                frames?.release()
                gl.release()
            }
            frames = null
            gl.destroy()
            this.gl = null
        }

        fun updateOutput(width: Int, height: Int): Boolean {
            val gl = gl ?: return false
            frames?.release()
            frames = GlFrames(gl, width, height).also { it.bindBack() }
            return true
        }

        fun makeCurrent(enter: Boolean): Boolean {
            val gl = gl ?: return false
            if (!enter) {
                gl.release()
                return true
            }
            return gl.makeCurrent().also { if (it) frames?.bindBack() }
        }

        fun swap() {
            val frames = frames ?: return
            val show = this === current && (renderingEnabled || extraFrames.getAndUpdate { if (it > 0) it - 1 else 0 } > 0)
            frames.finishBack(show)
            if (show) {
                framesRendered.incrementAndGet()
                blank = false
                frameVersion.intValue++
            }
        }

        @Synchronized
        fun setWindow(report: MemorySegment, opaque: MemorySegment) {
            resize = if (report == MemorySegment.NULL) null else downcall(report, null, ADDRESS, JAVA_INT, JAVA_INT)
            resizeOpaque = opaque
            reportedSize?.let(::reportSize)
        }

        @Synchronized
        fun reportSize(size: Pair<Int, Int>) {
            resize?.invoke(resizeOpaque, size.first, size.second)
        }
    }

    fun allowFrames(count: Int) = extraFrames.set(count)

    fun clear() {
        blank = true
        current?.frames?.mailbox?.clear()
        frameVersion.intValue++
    }

    /** Render thread only; false when there is no picture to draw. */
    fun draw(canvas: Canvas, dst: Rect, host: GlHost): Boolean {
        val image = latestImage(host) ?: return false
        canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), dst, SamplingMode.LINEAR, null, true)
        return true
    }

    // A new size keeps the last picture of the old one on screen until the first picture
    // at the new one lands — no black flash on a resize or a variant switch.
    private fun latestImage(host: GlHost): Image? {
        // Nucleus replaces the window's GL context on a resize or a fullscreen switch; textures
        // imported into the old one mean nothing in the new.
        if (host.skia !== importedInto) {
            forget()
            importedInto = host.skia
        }
        if (blank) return forget()
        val frames = current?.frames ?: return forget()
        val slot = frames.mailbox.acquire() ?: return if (frames === shown) forget() else shownImage
        if (frames !== shown) {
            forget()
            shown = frames
        }
        val serial = frames.mailbox.frontSerial
        val frame = frames.slots[slot]
        frame.drawn.getAndSet(null)?.let { drawn ->
            host.current {
                Egl.waitSync(frames.display, drawn)
                Egl.destroySync(frames.display, drawn)
            }
        }
        val image = images[frame] ?: imported(host, frames, frame)?.also { images[frame] = it }
        if (image == null) {
            importsFailed.incrementAndGet()
            return shownImage
        }
        if (serial != shownSerial) {
            shownSerial = serial
            framesDrawn.incrementAndGet()
        }
        shownImage = image
        return image
    }

    private fun imported(host: GlHost, frames: GlFrames, frame: GlFrames.Slot): Image? = host.current {
        frames.whileLive {
            val texture = Gl.textureOf(frame.image)
            BackendTexture.makeGL(frames.width, frames.height, false, texture, Gl.TEXTURE_2D, Gl.RGBA8).use { backend ->
                Image.adoptTextureFrom(host.skia, backend, SurfaceOrigin.BOTTOM_LEFT, ColorType.RGBA_8888)
            }
        }.also { host.skia.resetGLAll() }
    }

    private fun forget(): Image? {
        images.values.forEach(Image::close)
        images.clear()
        shown = null
        shownSerial = -1
        shownImage = null
        return null
    }

    private companion object {
        const val MaxTextureSize = 8192
    }
}

/** A C function looking up GL and EGL entry points, shaped as Skia and VLC both call it: (opaque, name). */
internal val glProcLookup: MemorySegment get() = VideoOutputCallbacks.getProcAddress

/** One set of output callbacks for every player, each told apart by the opaque it was given. */
@Suppress("unused")
private object VideoOutputCallbacks {
    private val sinks = ConcurrentHashMap<Long, VlcVideoSink.Binding>()
    private val ids = AtomicLong()
    private val opaques = ConcurrentHashMap<VlcVideoSink.Binding, Long>()

    private const val Gles2 = 2

    private val lookup = MethodHandles.lookup()
    private val setup = upcall(lookup, this, "setup", JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS)
    private val cleanup = upcall(lookup, this, "cleanup", null, ADDRESS)
    private val window = upcall(lookup, this, "window", null, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    private val updateOutput = upcall(lookup, this, "updateOutput", JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS)
    private val swap = upcall(lookup, this, "swap", null, ADDRESS)
    private val makeCurrent = upcall(lookup, this, "makeCurrent", JAVA_BOOLEAN, ADDRESS, JAVA_BOOLEAN)
    val getProcAddress = upcall(lookup, this, "getProcAddress", ADDRESS, ADDRESS, ADDRESS)

    fun attach(player: MemorySegment, binding: VlcVideoSink.Binding) {
        val id = ids.incrementAndGet()
        sinks[id] = binding
        opaques[binding] = id
        val set = LibVlc.videoSetOutputCallbacks.invoke(
            player, Gles2, setup, cleanup, window, updateOutput, swap, makeCurrent, getProcAddress,
            MemorySegment.NULL, MemorySegment.NULL, MemorySegment.ofAddress(id),
        ) as Boolean
        check(set) { "libVLC refused GL output callbacks" }
    }

    fun detach(binding: VlcVideoSink.Binding) {
        opaques.remove(binding)?.let(sinks::remove)
    }

    private fun sink(opaque: MemorySegment) = sinks[opaque.address()]

    // The only callback handed a pointer to the opaque rather than the opaque itself.
    private fun setup(opaque: MemorySegment, config: MemorySegment, out: MemorySegment): Boolean {
        var ok = false
        guarded { ok = sinks[opaque.reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0).address()]?.setup() ?: false }
        return ok
    }

    private fun cleanup(opaque: MemorySegment) = guarded { sink(opaque)?.cleanup() }

    private fun window(opaque: MemorySegment, resize: MemorySegment, move: MemorySegment, press: MemorySegment, release: MemorySegment, reportOpaque: MemorySegment) =
        guarded { sink(opaque)?.setWindow(resize, reportOpaque) }

    // VLC fills the output in itself (RGBA, full range, BT.709, sRGB) and holds us to it.
    private fun updateOutput(opaque: MemorySegment, config: MemorySegment, output: MemorySegment): Boolean {
        var ok = false
        guarded {
            val size = config.reinterpret(2 * JAVA_INT.byteSize())
            ok = sink(opaque)?.updateOutput(size.get(JAVA_INT, 0), size.get(JAVA_INT, 4)) ?: false
        }
        return ok
    }

    private fun swap(opaque: MemorySegment) = guarded { sink(opaque)?.swap() }

    private fun makeCurrent(opaque: MemorySegment, enter: Boolean): Boolean {
        var ok = false
        guarded { ok = sink(opaque)?.makeCurrent(enter) ?: false }
        return ok
    }

    private fun getProcAddress(opaque: MemorySegment, name: MemorySegment): MemorySegment {
        var address = MemorySegment.NULL
        guarded { name.cString()?.let { address = Egl.proc(it) } }
        return address
    }
}
