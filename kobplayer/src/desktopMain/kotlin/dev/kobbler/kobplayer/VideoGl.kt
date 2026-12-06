package dev.kobbler.kobplayer

import org.jetbrains.skia.DirectContext
import java.lang.foreign.MemorySegment
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** The GL context the UI renders with, and the Skia context over it. */
internal interface GlHost {
    val skia: DirectContext

    /** Runs [block] with the UI's GL context current; null when that context is gone. */
    fun <T> current(block: () -> T): T?
}

/**
 * The EGL display the UI renders on. VLC draws video on that display too, so a frame is a
 * texture the UI samples in place rather than pixels copied across.
 */
internal object VideoGl {
    private val display = CompletableFuture<MemorySegment>()

    fun offer(display: MemorySegment) {
        if (display != MemorySegment.NULL) this.display.complete(display)
    }

    // VLC asks from its own thread when a video opens, which can be before the UI's first frame.
    fun awaitDisplay(): MemorySegment? = runCatching { display.get(DisplayWaitSeconds, TimeUnit.SECONDS) }.getOrNull()

    private val renderNode by lazy { display.getNow(null)?.let(Egl::renderNode) }

    /** The render node of the GPU the UI draws with; null for a software renderer or before the UI has said. */
    fun renderNode(): String? = if (display.isDone) renderNode else null

    private const val DisplayWaitSeconds = 5L
}
