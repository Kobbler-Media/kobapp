@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import cnames.structs.mpv_handle
import cnames.structs.mpv_render_context
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.convert
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import libmpv.*
import platform.EAGL.EAGLContext
import platform.EAGL.kEAGLRenderingAPIOpenGLES3
import platform.EAGL.presentRenderbuffer
import platform.EAGL.renderbufferStorage
import platform.QuartzCore.CAEAGLLayer
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync
import platform.gles3.GL_COLOR_ATTACHMENT0
import platform.gles3.GL_FRAMEBUFFER
import platform.gles3.GL_RENDERBUFFER
import platform.gles3.GL_RENDERBUFFER_HEIGHT
import platform.gles3.GL_RENDERBUFFER_WIDTH
import platform.gles3.glBindFramebuffer
import platform.gles3.glBindRenderbuffer
import platform.gles3.glDeleteFramebuffers
import platform.gles3.glDeleteRenderbuffers
import platform.gles3.glFramebufferRenderbuffer
import platform.gles3.glGenFramebuffers
import platform.gles3.glGenRenderbuffers
import platform.gles3.glGetRenderbufferParameteriv
import platform.posix.RTLD_LAZY
import platform.posix.dlopen
import platform.posix.dlsym

private val openGles = dlopen("/System/Library/Frameworks/OpenGLES.framework/OpenGLES", RTLD_LAZY)

private val glProcAddress = staticCFunction { _: COpaquePointer?, name: CPointer<ByteVar>? ->
    dlsym(openGles, name?.toKString())
}

// Called on mpv's threads, where no mpv call may be made: the frame is drawn on the GL queue.
private val onUpdate = staticCFunction { renderer: COpaquePointer? ->
    renderer!!.asStableRef<MpvGlRenderer>().get().scheduleDraw()
}

/**
 * mpv's render API on OpenGL ES, drawing into a [CAEAGLLayer]. Every GL and mpv_render_* call
 * runs on one serial queue with [gl] current, as the render API requires.
 */
internal class MpvGlRenderer(mpv: CPointer<mpv_handle>) {
    private val queue = dispatch_queue_create("kobplayer-mpv-gl", null)
    private val gl = EAGLContext(kEAGLRenderingAPIOpenGLES3)
    private val self = StableRef.create(this)
    private var context: CPointer<mpv_render_context>? = null
    private var framebuffer = 0u
    private var renderbuffer = 0u
    private var width = 0
    private var height = 0

    // Before any title opens: mpv's libmpv output fails to start without a render context.
    init {
        onGl {
            context = memScoped {
                val init = alloc<mpv_opengl_init_params> { get_proc_address = glProcAddress }
                val params = allocArray<mpv_render_param>(3)
                params[0].type = MPV_RENDER_PARAM_API_TYPE
                params[0].data = MPV_RENDER_API_TYPE_OPENGL.cstr.ptr
                params[1].type = MPV_RENDER_PARAM_OPENGL_INIT_PARAMS
                params[1].data = init.ptr
                params[2].type = MPV_RENDER_PARAM_INVALID
                val created = alloc<CPointerVar<mpv_render_context>>()
                if (mpv_render_context_create(created.ptr, mpv, params) < 0) null else created.value
            }
            context?.let { mpv_render_context_set_update_callback(it, onUpdate, self.asCPointer()) }
        }
    }

    fun scheduleDraw() = dispatch_async(queue) { current { draw(force = false) } }

    /** The layer's size or screen changed: storage follows it, and the picture is drawn again. */
    fun attach(layer: CAEAGLLayer) = dispatch_async(queue) {
        current {
            memScoped {
                if (framebuffer == 0u) {
                    val ids = alloc<UIntVar>()
                    glGenFramebuffers(1, ids.ptr)
                    framebuffer = ids.value
                    glGenRenderbuffers(1, ids.ptr)
                    renderbuffer = ids.value
                }
                glBindRenderbuffer(GL_RENDERBUFFER.convert(), renderbuffer)
                gl.renderbufferStorage(GL_RENDERBUFFER.convert(), fromDrawable = layer)
                val size = alloc<IntVar>()
                glGetRenderbufferParameteriv(GL_RENDERBUFFER.convert(), GL_RENDERBUFFER_WIDTH.convert(), size.ptr)
                width = size.value
                glGetRenderbufferParameteriv(GL_RENDERBUFFER.convert(), GL_RENDERBUFFER_HEIGHT.convert(), size.ptr)
                height = size.value
                glBindFramebuffer(GL_FRAMEBUFFER.convert(), framebuffer)
                glFramebufferRenderbuffer(GL_FRAMEBUFFER.convert(), GL_COLOR_ATTACHMENT0.convert(), GL_RENDERBUFFER.convert(), renderbuffer)
            }
            draw(force = true)
        }
    }

    /** Before the mpv core goes, which UB follows otherwise. */
    fun free() {
        onGl {
            context?.let(::mpv_render_context_free)
            context = null
            memScoped {
                if (framebuffer != 0u) glDeleteFramebuffers(1, alloc<UIntVar> { value = framebuffer }.ptr)
                if (renderbuffer != 0u) glDeleteRenderbuffers(1, alloc<UIntVar> { value = renderbuffer }.ptr)
            }
            framebuffer = 0u
            renderbuffer = 0u
        }
        self.dispose()
    }

    private fun draw(force: Boolean) {
        val context = context ?: return
        val frame = (mpv_render_context_update(context) and MPV_RENDER_UPDATE_FRAME.convert<ULong>()) != 0uL
        if (!frame && !force) return
        val target = framebuffer != 0u && width > 0 && height > 0
        if (!target && !frame) return
        memScoped {
            val one = alloc<IntVar> { value = 1 }
            val params = allocArray<mpv_render_param>(3)
            if (target) {
                params[0].type = MPV_RENDER_PARAM_OPENGL_FBO
                params[0].data = alloc<mpv_opengl_fbo> {
                    fbo = framebuffer.toInt()
                    w = width
                    h = height
                    internal_format = 0
                }.ptr
                params[1].type = MPV_RENDER_PARAM_FLIP_Y
                params[1].data = one.ptr
            } else {
                // Nowhere to draw yet: the frame is let go so playback does not wait on it.
                params[0].type = MPV_RENDER_PARAM_SKIP_RENDERING
                params[0].data = one.ptr
                params[1].type = MPV_RENDER_PARAM_INVALID
            }
            params[2].type = MPV_RENDER_PARAM_INVALID
            mpv_render_context_render(context, params)
        }
        if (target) {
            glBindRenderbuffer(GL_RENDERBUFFER.convert(), renderbuffer)
            gl.presentRenderbuffer(GL_RENDERBUFFER.convert())
            mpv_render_context_report_swap(context)
        }
    }

    private inline fun current(block: () -> Unit) {
        EAGLContext.setCurrentContext(gl)
        block()
    }

    private fun onGl(block: () -> Unit) = dispatch_sync(queue) { current(block) }
}
