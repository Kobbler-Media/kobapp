package dev.kobbler.kobplayer

import java.lang.foreign.MemorySegment
import java.util.concurrent.atomic.AtomicReference

/**
 * The textures VLC draws video into, at one size. Each is also an EGLImage, which the UI's
 * own GL context binds as a texture of its own: same memory, no copy.
 */
internal class GlFrames(private val gl: GlContext, val width: Int, val height: Int) {

    inner class Slot(val texture: Int, val framebuffer: Int, val image: MemorySegment) {
        // Signals once VLC's drawing of this frame is done on the GPU; whoever shows it waits on it.
        val drawn = AtomicReference<MemorySegment?>(null)
    }

    val display: MemorySegment get() = gl.display
    val mailbox = FrameMailbox(FrameSlots)

    // VLC's thread, with the context current, from here on.
    val slots: List<Slot> = List(FrameSlots) {
        val texture = Gl.rgbaTexture(width, height)
        Slot(texture, Gl.framebufferOf(texture), Egl.textureImage(gl.display, gl.context, texture))
    }

    private var back = mailbox.lock()

    private var released = false

    val backFramebuffer: Int get() = slots[back].framebuffer

    fun bindBack() = Gl.bindFramebuffer(backFramebuffer)

    /** VLC finished drawing the back frame: [show] it or not, and draw the next one elsewhere. */
    fun finishBack(show: Boolean) {
        if (show) {
            val slot = slots[back]
            if (gl.fences) {
                slot.drawn.getAndSet(Egl.fence(gl.display))?.let { Egl.destroySync(gl.display, it) }
                Gl.flush()
            } else {
                Gl.finish()
            }
        }
        mailbox.unlock(back)
        if (show) mailbox.publish(back)
        back = mailbox.lock()
        bindBack()
    }

    /** Runs [block] only while the frames' images still exist. */
    @Synchronized
    fun <T> whileLive(block: () -> T): T? = if (released) null else block()

    // With the context current. A texture the UI made from an image keeps its memory alive.
    @Synchronized
    fun release() {
        if (released) return
        released = true
        slots.forEach { slot ->
            slot.drawn.getAndSet(null)?.let { Egl.destroySync(gl.display, it) }
            Egl.destroyImage(gl.display, slot.image)
            Gl.deleteFramebuffer(slot.framebuffer)
            Gl.deleteTexture(slot.texture)
        }
    }
}
