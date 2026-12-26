package dev.kobbler.kobplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.GLAssembledInterface
import org.jetbrains.skia.makeGLWithInterface
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.coroutines.CoroutineContext
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import kotlin.test.assertTrue

internal fun withPlayer(
    config: PlayerConfig = PlayerConfig(hardwareAcceleration = false),
    vlcLog: File? = null,
    timeoutMs: Long = 20_000,
    block: suspend (DesktopPlayer) -> Unit,
) {
    val scope = Dispatchers.Default + SupervisorJob()
    val player = testPlayer(scope, config, vlcLog?.path)
    try {
        runBlocking { withTimeout(timeoutMs) { block(player) } }
    } finally {
        player.release()
        scope.cancel()
    }
}

// The app's VideoSurface tells VLC which display the UI renders on; a test has no UI.
internal fun testPlayer(context: CoroutineContext, config: PlayerConfig, vlcLog: String? = null): DesktopPlayer {
    DesktopPlayer.prepareLibraries()
    VideoGl.offer(TestGl.display)
    return DesktopPlayer(context, config, vlcLog)
}

internal fun withMpvPlayer(
    config: PlayerConfig = PlayerConfig(hardwareAcceleration = false, engine = PlayerEngine.Mpv),
    timeoutMs: Long = 20_000,
    block: suspend (DesktopMpvPlayer) -> Unit,
) {
    val scope = Dispatchers.Default + SupervisorJob()
    VideoGl.offer(TestGl.display)
    val player = DesktopMpvPlayer(scope, config)
    try {
        runBlocking { withTimeout(timeoutMs) { block(player) } }
    } finally {
        player.release()
        scope.cancel()
    }
}

internal suspend fun <T> StateFlow<T>.await(what: String, predicate: (T) -> Boolean): T =
    runCatching { withTimeout(10_000) { first(predicate) } }.getOrElse { error("$what; last $value") }

/** The sink's newest frame as the UI would paint it, once one passes [accept]. */
internal fun awaitFrame(sink: DesktopVideo, host: TestGlHost = TestGl, timeoutMs: Long = 10_000, accept: (Bitmap) -> Boolean = { true }): Bitmap? {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000
    while (System.nanoTime() < deadline) {
        host.paint(sink)?.takeIf(accept)?.let { return it }
        Thread.sleep(20)
    }
    return null
}

private fun Bitmap.channels(x: Int, y: Int) = getColor(x, y).let { Triple(it shr 16 and 0xff, it shr 8 and 0xff, it and 0xff) }

internal fun Bitmap.isRed(x: Int, y: Int) = channels(x, y).let { (r, g, b) -> r > 200 && g < 40 && b < 40 }

internal fun Bitmap.isBlue(x: Int, y: Int) = channels(x, y).let { (r, g, b) -> r < 40 && g < 40 && b > 200 }

internal fun Bitmap.isBright(x: Int, y: Int) = channels(x, y).let { (r, g, b) -> minOf(r, g, b) > 160 }

internal fun assertPaintsRed(frame: Bitmap, label: String) {
    val (w, h) = frame.width to frame.height
    listOf(0 to 0, w - 1 to 0, 0 to h - 1, w - 1 to h - 1, w / 2 to h / 2).forEach { (x, y) ->
        assertTrue(frame.isRed(x, y), "$label: pixel $x,$y of $w×$h is #%08x".format(frame.getColor(x, y)))
    }
}

// An Intel or AMD GPU: the ones VLC decodes on through VA-API.
internal fun vaapiRenderNode(): String? = renderNode("0x8086", "0x1002")

internal fun nvidiaRenderNode(): String? = renderNode("0x10de")

private fun renderNode(vararg vendors: String): String? = File("/dev/dri").listFiles { f -> f.name.startsWith("renderD") }
    ?.sortedBy { it.name }
    ?.firstOrNull { pciVendor(it.path) in vendors }
    ?.path

private object EglDevices {
    const val PlatformDevice = 0x313F

    class Device(val handle: MemorySegment, val renderNode: String?)

    private val queryDevices = downcall(Egl.proc("eglQueryDevicesEXT"), JAVA_INT, JAVA_INT, ADDRESS, ADDRESS)

    fun all(): List<Device> = Arena.ofConfined().use { arena ->
        val devices = arena.allocate(ADDRESS, 16)
        val count = arena.allocate(JAVA_INT)
        queryDevices.invoke(16, devices, count)
        List(count.get(JAVA_INT, 0)) { i ->
            val handle = devices.getAtIndex(ADDRESS, i.toLong())
            Device(handle, Egl.deviceRenderNode(handle))
        }
    }
}

/** The UI's GL context as a test has it: the display VLC renders on, and Skia over a context there. */
internal open class TestGlHost(val display: MemorySegment) : GlHost {
    private val context by lazy { checkNotNull(GlContext.create(display, GlApi.OpenGl)) { "no desktop GL context on the test display" } }
    private val depth = ThreadLocal.withInitial { 0 }

    override val skia: DirectContext by lazy {
        current { DirectContext.makeGLWithInterface(GLAssembledInterface.createFromNativePointers(0, glProcLookup.address())) }!!
    }

    @Synchronized
    override fun <T> current(block: () -> T): T {
        val outermost = depth.get() == 0
        if (outermost) check(context.makeCurrent()) { "test GL context not current" }
        depth.set(depth.get() + 1)
        try {
            return block()
        } finally {
            depth.set(depth.get() - 1)
            if (outermost) context.release()
        }
    }

    fun paint(sink: DesktopVideo): Bitmap? = current {
        val (w, h) = sink.renderSize ?: return@current null
        Surface.makeRenderTarget(skia, false, ImageInfo.makeN32Premul(w, h)).use { surface ->
            if (!sink.draw(surface.canvas, Rect.makeWH(w.toFloat(), h.toFloat()), this)) return@current null
            Bitmap().also {
                it.allocN32Pixels(w, h)
                check(surface.readPixels(it, 0, 0)) { "readback failed" }
            }
        }
    }
}

/**
 * Stands in for Nucleus, on the GPU VA-API decodes on, as the UI's own display would be: VLC
 * can import its surfaces only on the device that decoded them.
 */
internal object TestGl : TestGlHost(
    EglDevices.all().let { devices ->
        val device = devices.firstOrNull { it.renderNode == vaapiRenderNode() } ?: devices.firstOrNull { it.renderNode != null }
        Egl.platformDisplay(EglDevices.PlatformDevice, checkNotNull(device) { "no EGL device with a render node" }.handle)
    },
)
