package dev.kobbler.kobplayer

import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect
import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandles
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * mpv's own renderer (libplacebo, through its render API) draws each picture, scaled, converted
 * and subtitled, into textures of an EGL context on the UI's display, which the UI samples in
 * place, as with VLC. A VA-API picture goes decoder → dmabuf → screen without a copy.
 */
internal class MpvVideoSink(
    private val mpv: MemorySegment,
    private val onPart: (PictureCrop) -> Unit,
    private val pictureSize: () -> Pair<Int, Int>?,
) : DesktopVideo {
    private val imports = FrameImports()
    override val frameVersion get() = imports.frameVersion
    val framesDrawn get() = imports.framesDrawn
    val framesRendered = AtomicLong()

    @Volatile private var frames: GlFrames? = null
    @Volatile private var wantedSize: Pair<Int, Int>? = null
    private val signal = Object()
    private var updated = false
    private var resized = false
    private var stopping = false

    private val contextReady = java.util.concurrent.CountDownLatch(1)
    private val id = MpvRenderCallbacks.register(this)
    private val renderer = thread(name = "kobplayer-mpv-render", isDaemon = true) { render() }

    override fun reportSize(width: Int, height: Int, part: PictureCrop) {
        onPart(part)
        val size = width.coerceIn(1, MaxVideoTextureSize) to height.coerceIn(1, MaxVideoTextureSize)
        if (size == wantedSize) return
        wantedSize = size
        wake { resized = true }
    }

    /** vo=libmpv fails a file opened before the render context exists. */
    fun awaitContext() = contextReady.await(ContextWaitMs, java.util.concurrent.TimeUnit.MILLISECONDS)

    override val renderSize get() = frames?.let { it.width to it.height }

    override fun draw(canvas: Canvas, dst: Rect, host: GlHost): Boolean = imports.draw(canvas, dst, host, frames)

    fun clear() = imports.clear(frames)

    /** Frees the render context; mpv's core must outlive it. */
    fun shutdown() {
        wake { stopping = true }
        renderer.join(ShutdownWaitMs)
        MpvRenderCallbacks.unregister(id)
    }

    fun onUpdate() = wake { updated = true }

    private fun wake(change: () -> Unit) = synchronized(signal) {
        change()
        signal.notifyAll()
    }

    private fun render() {
        try {
            renderOn(VideoGl.awaitDisplay())
        } finally {
            contextReady.countDown()
        }
    }

    private fun renderOn(display: MemorySegment?) {
        if (display == null) {
            System.err.println("kobplayer: the UI never said which EGL display it renders on; no video")
            return
        }
        val gl = GlContext.create(display, GlApi.Gles) ?: return
        if (!gl.makeCurrent()) return gl.destroy()
        val renderFd = VideoGl.renderNode()?.let(::openRenderNode) ?: -1
        val context = createContext(renderFd)
        try {
            if (context != MemorySegment.NULL) {
                contextReady.countDown()
                loop(gl, context)
            }
        } finally {
            if (context != MemorySegment.NULL) LibMpv.renderContextFree.invoke(context)
            frames?.release()
            frames = null
            gl.release()
            gl.destroy()
            if (renderFd >= 0) closeFd.invoke(renderFd)
        }
    }

    private fun createContext(renderFd: Int): MemorySegment = Arena.ofConfined().use { arena ->
        val init = arena.allocate(16).apply {
            set(ADDRESS, 0, glProcLookup)
            set(ADDRESS, 8, MemorySegment.NULL)
        }
        // The GPU the UI renders on, for VA-API's display: a picture decoded anywhere else fails the import.
        val drm = arena.allocate(32).apply {
            set(JAVA_INT, 0, -1)
            set(JAVA_INT, 4, -1)
            set(JAVA_INT, 8, -1)
            set(ADDRESS, 16, MemorySegment.NULL)
            set(JAVA_INT, 24, renderFd)
        }
        val params = renderParams(
            arena,
            LibMpv.RENDER_PARAM_API_TYPE to arena.allocateFrom("opengl"),
            LibMpv.RENDER_PARAM_OPENGL_INIT_PARAMS to init,
            LibMpv.RENDER_PARAM_DRM_DISPLAY_V2 to drm,
        )
        val out = arena.allocate(ADDRESS)
        if ((LibMpv.renderContextCreate.invoke(out, mpv, params) as Int) < 0) {
            System.err.println("kobplayer: mpv refused an OpenGL render context; no video")
            return MemorySegment.NULL
        }
        out.get(ADDRESS, 0).also { LibMpv.renderContextSetUpdateCallback.invoke(it, MpvRenderCallbacks.update, MemorySegment.ofAddress(id)) }
    }

    private fun loop(gl: GlContext, context: MemorySegment) {
        while (true) {
            val (resize, update) = synchronized(signal) {
                while (!updated && !resized && !stopping) signal.wait()
                if (stopping) return
                (resized to updated).also {
                    resized = false
                    updated = false
                }
            }
            if (resize) wantedSize?.let { (width, height) ->
                frames?.release()
                frames = GlFrames(gl, width, height)
            }
            val newFrame = update && (LibMpv.renderContextUpdate.invoke(context) as Long) and LibMpv.RENDER_UPDATE_FRAME != 0L
            // Until the UI reports the size it shows the picture at, render at the picture's own.
            if (newFrame && frames == null) pictureSize()?.let { (width, height) ->
                frames = GlFrames(gl, width.coerceIn(1, MaxVideoTextureSize), height.coerceIn(1, MaxVideoTextureSize))
            }
            val target = frames ?: continue
            // A redraw before mpv's first picture would publish a black frame.
            if (newFrame || (resize && framesRendered.get() > 0)) renderInto(context, target)
        }
    }

    private fun renderInto(context: MemorySegment, target: GlFrames) = Arena.ofConfined().use { arena ->
        val fbo = arena.allocate(16).apply {
            set(JAVA_INT, 0, target.backFramebuffer)
            set(JAVA_INT, 4, target.width)
            set(JAVA_INT, 8, target.height)
            set(JAVA_INT, 12, 0)
        }
        // GL's own row order, bottom up, as the UI imports the textures.
        val params = renderParams(
            arena,
            LibMpv.RENDER_PARAM_OPENGL_FBO to fbo,
            LibMpv.RENDER_PARAM_FLIP_Y to arena.allocateFrom(JAVA_INT, 1),
        )
        LibMpv.renderContextRender.invoke(context, params)
        LibMpv.renderContextReportSwap.invoke(context)
        target.finishBack(true)
        framesRendered.incrementAndGet()
        imports.published()
    }

    private fun renderParams(arena: Arena, vararg params: Pair<Int, MemorySegment>): MemorySegment =
        arena.allocate(16L * (params.size + 1)).apply {
            params.forEachIndexed { i, (type, data) ->
                set(JAVA_INT, 16L * i, type)
                set(ADDRESS, 16L * i + 8, data)
            }
            set(JAVA_INT, 16L * params.size, 0)
            set(ADDRESS, 16L * params.size + 8, MemorySegment.NULL)
        }

    private companion object {
        const val ShutdownWaitMs = 5_000L
        const val ContextWaitMs = 5_000L
        const val O_RDWR_CLOEXEC = 0x80002

        private val libc = Linker.nativeLinker().defaultLookup()
        private val open = libc.function("open", JAVA_INT, ADDRESS, JAVA_INT)
        val closeFd = libc.function("close", JAVA_INT, JAVA_INT)

        fun openRenderNode(path: String): Int? =
            Arena.ofConfined().use { (open.invoke(it.allocateFrom(path), O_RDWR_CLOEXEC) as Int).takeIf { fd -> fd >= 0 } }
    }
}

/** mpv's render update callback for every sink, each told apart by the opaque it was given. Signals only: it may not call mpv. */
@Suppress("unused")
private object MpvRenderCallbacks {
    private val sinks = ConcurrentHashMap<Long, MpvVideoSink>()
    private val ids = AtomicLong()

    val update: MemorySegment = upcall(MethodHandles.lookup(), this, "onUpdate", null, ADDRESS)

    fun register(sink: MpvVideoSink): Long = ids.incrementAndGet().also { sinks[it] = sink }

    fun unregister(id: Long) {
        sinks.remove(id)
    }

    private fun onUpdate(opaque: MemorySegment) = guarded { sinks[opaque.address()]?.onUpdate() }
}
