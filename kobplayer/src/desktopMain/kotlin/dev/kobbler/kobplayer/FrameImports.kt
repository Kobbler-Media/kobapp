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
import java.util.concurrent.atomic.AtomicLong

/** The UI's side of a player's [GlFrames]: each finished frame taken in as a Skia image and drawn. */
internal class FrameImports {
    val frameVersion = mutableIntStateOf(0)

    /** Frames the UI drew; the rest were overtaken first. */
    val framesDrawn = AtomicLong()

    /** Frames the UI's GL context could not take in: it had no context current to do it with. */
    val importsFailed = AtomicLong()

    @Volatile
    private var blank = false

    private var shown: GlFrames? = null
    private var importedInto: DirectContext? = null
    private var shownSerial = -1L
    private var shownImage: Image? = null
    private val images = HashMap<GlFrames.Slot, Image>()

    /** A frame was published; any thread. */
    fun published() {
        blank = false
        frameVersion.intValue++
    }

    fun clear(frames: GlFrames?) {
        blank = true
        frames?.mailbox?.clear()
        frameVersion.intValue++
    }

    /** Render thread only; false when there is no picture to draw. */
    fun draw(canvas: Canvas, dst: Rect, host: GlHost, frames: GlFrames?): Boolean {
        val image = latestImage(host, frames) ?: return false
        canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), dst, SamplingMode.LINEAR, null, true)
        return true
    }

    // A new size keeps the last picture of the old one on screen until the first picture
    // at the new one lands — no black flash on a resize or a variant switch.
    private fun latestImage(host: GlHost, frames: GlFrames?): Image? {
        // Nucleus replaces the window's GL context on a resize or a fullscreen switch; textures
        // imported into the old one mean nothing in the new.
        if (host.skia !== importedInto) {
            forget()
            importedInto = host.skia
        }
        if (blank) return forget()
        frames ?: return forget()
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
}
