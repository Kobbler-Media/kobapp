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
import java.lang.foreign.ValueLayout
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
internal class VlcVideoSink(private val onAspect: (Int, Int) -> Unit) : DesktopVideo {
    private val imports = FrameImports()
    override val frameVersion get() = imports.frameVersion

    @Volatile
    var renderingEnabled = false

    @Volatile
    private var reportedSize: Pair<Int, Int>? = null

    /** The shape the UI shows the whole picture in, of which VLC renders what its window covers. */
    @Volatile
    var pictureAspect: Pair<Int, Int>? = null
        private set

    @Volatile
    private var reportedPart = WholePicture

    private val extraFrames = AtomicInteger(0)

    /** Frames VLC finished for showing, and the ones the UI drew; the rest were overtaken first. */
    val framesRendered = AtomicLong()
    val framesDrawn get() = imports.framesDrawn

    /** Frames the UI's GL context could not take in: it had no context current to do it with. */
    val importsFailed get() = imports.importsFailed

    @Volatile
    private var current: Binding? = null

    // A player taken over while stuck can still call back whenever it comes unstuck: it
    // renders into frames of its own until it is released.
    private val bindings = ConcurrentHashMap<Long, Binding>()

    override val renderSize: Pair<Int, Int>? get() = current?.frames?.let { it.width to it.height }

    fun attach(player: MemorySegment) {
        val binding = Binding()
        bindings[player.address()] = binding
        current = binding
        VideoOutputCallbacks.attach(player, binding)
    }

    fun detach(player: MemorySegment) {
        bindings.remove(player.address())?.let(VideoOutputCallbacks::detach)
    }

    override fun reportSize(width: Int, height: Int, part: PictureCrop) {
        val size = width.coerceIn(1, MaxTextureSize) to height.coerceIn(1, MaxTextureSize)
        val aspect = pictureAspect(size.first, size.second, part)
        reportedPart = part
        if (size != reportedSize) {
            reportedSize = size
            current?.reportSize(size)
        }
        if (aspect != pictureAspect) {
            pictureAspect = aspect
            onAspect(aspect.first, aspect.second)
        }
    }

    /** Moves VLC's mouse to a point of the whole picture, in fractions of it. */
    fun pointAt(x: Float, y: Float, press: Boolean) {
        val (width, height) = reportedSize ?: return
        val (left, top) = windowPoint(x, y, width, height, reportedPart)
        current?.reportMouse(left, top, press)
    }

    inner class Binding {
        @Volatile
        var frames: GlFrames? = null
            private set

        private var gl: GlContext? = null
        private var resize: MethodHandle? = null
        private var mouseMove: MethodHandle? = null
        private var mousePress: MethodHandle? = null
        private var mouseRelease: MethodHandle? = null
        private var windowOpaque: MemorySegment = MemorySegment.NULL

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
            // VLC blends its overlays into the alpha too, and the window would show through them.
            if (show) Gl.makeOpaque()
            frames.finishBack(show)
            if (show) {
                framesRendered.incrementAndGet()
                imports.published()
            }
        }

        @Synchronized
        fun setWindow(report: MemorySegment, move: MemorySegment, press: MemorySegment, release: MemorySegment, opaque: MemorySegment) {
            resize = reporter(report, JAVA_INT, JAVA_INT)
            mouseMove = reporter(move, JAVA_INT, JAVA_INT)
            mousePress = reporter(press, JAVA_INT)
            mouseRelease = reporter(release, JAVA_INT)
            windowOpaque = opaque
            reportedSize?.let(::reportSize)
        }

        @Synchronized
        fun reportSize(size: Pair<Int, Int>) {
            resize?.invoke(windowOpaque, size.first, size.second)
        }

        @Synchronized
        fun reportMouse(x: Int, y: Int, press: Boolean) {
            mouseMove?.invoke(windowOpaque, x, y)
            if (!press) return
            mousePress?.invoke(windowOpaque, LeftButton)
            mouseRelease?.invoke(windowOpaque, LeftButton)
        }

        private fun reporter(address: MemorySegment, vararg args: ValueLayout): MethodHandle? =
            if (address == MemorySegment.NULL) null else downcall(address, null, ADDRESS, *args)
    }

    fun allowFrames(count: Int) = extraFrames.set(count)

    fun clear() = imports.clear(current?.frames)

    override fun draw(canvas: Canvas, dst: Rect, host: GlHost): Boolean = imports.draw(canvas, dst, host, current?.frames)

    private companion object {
        const val MaxTextureSize = 8192
        const val LeftButton = 0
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
        guarded { sink(opaque)?.setWindow(resize, move, press, release, reportOpaque) }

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
