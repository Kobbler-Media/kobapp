package dev.kobbler.kobplayer

import java.lang.foreign.Arena
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle

// EGL 1.5 and the extensions the video path needs, as libglvnd's libEGL dispatches them.
internal object Egl {
    private val lib = SymbolLookup.libraryLookup("libEGL.so.1", Arena.global())

    private val getProcAddress = lib.function("eglGetProcAddress", ADDRESS, ADDRESS)
    private val getCurrentDisplay = lib.function("eglGetCurrentDisplay", ADDRESS)
    private val getPlatformDisplay = lib.function("eglGetPlatformDisplay", ADDRESS, JAVA_INT, ADDRESS, ADDRESS)
    private val initialize = lib.function("eglInitialize", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    private val queryString = lib.function("eglQueryString", ADDRESS, ADDRESS, JAVA_INT)
    private val bindApi = lib.function("eglBindAPI", JAVA_INT, JAVA_INT)
    private val createContext = lib.function("eglCreateContext", ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    private val destroyContext = lib.function("eglDestroyContext", JAVA_INT, ADDRESS, ADDRESS)
    private val makeCurrent = lib.function("eglMakeCurrent", JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS)

    private val createImage by lazy { extension("eglCreateImageKHR", ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS) }
    private val destroyImage by lazy { extension("eglDestroyImageKHR", JAVA_INT, ADDRESS, ADDRESS) }
    private val createSync by lazy { extension("eglCreateSyncKHR", ADDRESS, ADDRESS, JAVA_INT, ADDRESS) }
    private val waitSync by lazy { extension("eglWaitSyncKHR", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT) }
    private val destroySync by lazy { extension("eglDestroySyncKHR", JAVA_INT, ADDRESS, ADDRESS) }
    private val queryDisplayAttrib by lazy { extension("eglQueryDisplayAttribEXT", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS) }
    private val queryDeviceString by lazy { extension("eglQueryDeviceStringEXT", ADDRESS, ADDRESS, JAVA_INT) }

    private const val NONE = 0x3038
    private const val EXTENSIONS = 0x3055
    private const val CONTEXT_MAJOR_VERSION = 0x3098
    private const val GL_TEXTURE_2D_KHR = 0x30B1
    private const val GL_TEXTURE_LEVEL_KHR = 0x30BC
    private const val IMAGE_PRESERVED_KHR = 0x30D2
    private const val SYNC_FENCE_KHR = 0x30F9
    private const val DEVICE_EXT = 0x322C
    private const val DRM_RENDER_NODE_FILE_EXT = 0x3377

    private fun extension(name: String, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle =
        downcall(proc(name).takeUnless { it == MemorySegment.NULL } ?: throw UnsatisfiedLinkError(name), result, *args)

    // libglvnd's eglGetProcAddress resolves GL entry points for whichever context is current;
    // EGL's own functions come straight from libEGL.
    fun proc(name: String): MemorySegment =
        lib.find(name).orElse(null) ?: Arena.ofConfined().use { getProcAddress.invoke(it.allocateFrom(name)) as MemorySegment }

    fun currentDisplay(): MemorySegment = getCurrentDisplay.invoke() as MemorySegment

    fun platformDisplay(platform: Int, native: MemorySegment): MemorySegment {
        val display = getPlatformDisplay.invoke(platform, native, MemorySegment.NULL) as MemorySegment
        check(display != MemorySegment.NULL && initialize.invoke(display, MemorySegment.NULL, MemorySegment.NULL) as Int == 1) { "no EGL display for platform $platform" }
        return display
    }

    /** The DRM render node of the GPU behind [display]; null for a software renderer. */
    fun renderNode(display: MemorySegment): String? = runCatching {
        Arena.ofConfined().use { arena ->
            val device = arena.allocate(ADDRESS)
            if (queryDisplayAttrib.invoke(display, DEVICE_EXT, device) as Int != 1) return@use null
            deviceRenderNode(device.get(ADDRESS, 0))
        }
    }.getOrNull()

    fun deviceRenderNode(device: MemorySegment): String? = (queryDeviceString.invoke(device, DRM_RENDER_NODE_FILE_EXT) as MemorySegment).cString()

    fun extensions(display: MemorySegment): Set<String> =
        (queryString.invoke(display, EXTENSIONS) as MemorySegment).cString()?.split(' ')?.filter(String::isNotEmpty)?.toSet().orEmpty()

    fun createContext(display: MemorySegment, api: GlApi): MemorySegment = Arena.ofConfined().use { arena ->
        bindApi.invoke(api.egl)
        val attributes = if (api == GlApi.Gles) arena.allocateFrom(JAVA_INT, CONTEXT_MAJOR_VERSION, 3, NONE) else arena.allocateFrom(JAVA_INT, NONE)
        createContext.invoke(display, MemorySegment.NULL, MemorySegment.NULL, attributes) as MemorySegment
    }

    fun destroyContext(display: MemorySegment, context: MemorySegment) {
        destroyContext.invoke(display, context)
    }

    fun makeCurrent(display: MemorySegment, api: GlApi, context: MemorySegment): Boolean {
        bindApi.invoke(api.egl)
        return makeCurrent.invoke(display, MemorySegment.NULL, MemorySegment.NULL, context) as Int == 1
    }

    fun textureImage(display: MemorySegment, context: MemorySegment, texture: Int): MemorySegment = Arena.ofConfined().use { arena ->
        val attributes = arena.allocateFrom(JAVA_INT, GL_TEXTURE_LEVEL_KHR, 0, IMAGE_PRESERVED_KHR, 1, NONE)
        createImage.invoke(display, context, GL_TEXTURE_2D_KHR, MemorySegment.ofAddress(texture.toLong()), attributes) as MemorySegment
    }

    fun destroyImage(display: MemorySegment, image: MemorySegment) {
        destroyImage.invoke(display, image)
    }

    fun fence(display: MemorySegment): MemorySegment = createSync.invoke(display, SYNC_FENCE_KHR, MemorySegment.NULL) as MemorySegment

    /** Holds back what the current context does next, on the GPU, until [sync] signals. */
    fun waitSync(display: MemorySegment, sync: MemorySegment) {
        waitSync.invoke(display, sync, 0)
    }

    fun destroySync(display: MemorySegment, sync: MemorySegment) {
        destroySync.invoke(display, sync)
    }
}

internal enum class GlApi(val egl: Int) {
    Gles(0x30A0),
    OpenGl(0x30A2),
}

internal object Gl {
    const val TEXTURE_2D = 0x0DE1
    const val RGBA8 = 0x8058
    private const val RGBA = 0x1908
    private const val UNSIGNED_BYTE = 0x1401
    private const val TEXTURE_MAG_FILTER = 0x2800
    private const val TEXTURE_MIN_FILTER = 0x2801
    private const val TEXTURE_WRAP_S = 0x2802
    private const val TEXTURE_WRAP_T = 0x2803
    private const val LINEAR = 0x2601
    private const val CLAMP_TO_EDGE = 0x812F
    private const val FRAMEBUFFER = 0x8D40
    private const val COLOR_ATTACHMENT0 = 0x8CE0
    private const val COLOR_BUFFER_BIT = 0x4000

    private fun gl(name: String, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle =
        downcall(Egl.proc(name).takeUnless { it == MemorySegment.NULL } ?: throw UnsatisfiedLinkError(name), result, *args)

    private val genTextures by lazy { gl("glGenTextures", null, JAVA_INT, ADDRESS) }
    private val deleteTextures by lazy { gl("glDeleteTextures", null, JAVA_INT, ADDRESS) }
    private val bindTexture by lazy { gl("glBindTexture", null, JAVA_INT, JAVA_INT) }
    private val texParameteri by lazy { gl("glTexParameteri", null, JAVA_INT, JAVA_INT, JAVA_INT) }
    private val texImage2D by lazy {
        gl("glTexImage2D", null, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS)
    }
    private val genFramebuffers by lazy { gl("glGenFramebuffers", null, JAVA_INT, ADDRESS) }
    private val deleteFramebuffers by lazy { gl("glDeleteFramebuffers", null, JAVA_INT, ADDRESS) }
    private val bindFramebuffer by lazy { gl("glBindFramebuffer", null, JAVA_INT, JAVA_INT) }
    private val framebufferTexture2D by lazy { gl("glFramebufferTexture2D", null, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT) }
    private val colorMask by lazy { gl("glColorMask", null, JAVA_BYTE, JAVA_BYTE, JAVA_BYTE, JAVA_BYTE) }
    private val clearColor by lazy { gl("glClearColor", null, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT) }
    private val clear by lazy { gl("glClear", null, JAVA_INT) }
    private val flush by lazy { gl("glFlush", null) }
    private val finish by lazy { gl("glFinish", null) }
    private val eglImageTargetTexture2D by lazy { gl("glEGLImageTargetTexture2DOES", null, JAVA_INT, ADDRESS) }

    private fun generate(with: MethodHandle): Int = Arena.ofConfined().use { arena ->
        arena.allocate(JAVA_INT).also { with.invoke(1, it) }.get(JAVA_INT, 0)
    }

    private fun delete(with: MethodHandle, name: Int) = Arena.ofConfined().use { arena ->
        with.invoke(1, arena.allocateFrom(JAVA_INT, name))
    }

    private fun linearClamped() {
        texParameteri.invoke(TEXTURE_2D, TEXTURE_MIN_FILTER, LINEAR)
        texParameteri.invoke(TEXTURE_2D, TEXTURE_MAG_FILTER, LINEAR)
        texParameteri.invoke(TEXTURE_2D, TEXTURE_WRAP_S, CLAMP_TO_EDGE)
        texParameteri.invoke(TEXTURE_2D, TEXTURE_WRAP_T, CLAMP_TO_EDGE)
    }

    fun rgbaTexture(width: Int, height: Int): Int = generate(genTextures).also { texture ->
        bindTexture.invoke(TEXTURE_2D, texture)
        linearClamped()
        texImage2D.invoke(TEXTURE_2D, 0, RGBA8, width, height, 0, RGBA, UNSIGNED_BYTE, MemorySegment.NULL)
        bindTexture.invoke(TEXTURE_2D, 0)
    }

    fun textureOf(image: MemorySegment): Int = generate(genTextures).also { texture ->
        bindTexture.invoke(TEXTURE_2D, texture)
        linearClamped()
        eglImageTargetTexture2D.invoke(TEXTURE_2D, image)
        bindTexture.invoke(TEXTURE_2D, 0)
    }

    fun framebufferOf(texture: Int): Int = generate(genFramebuffers).also { framebuffer ->
        bindFramebuffer.invoke(FRAMEBUFFER, framebuffer)
        framebufferTexture2D.invoke(FRAMEBUFFER, COLOR_ATTACHMENT0, TEXTURE_2D, texture, 0)
    }

    fun bindFramebuffer(framebuffer: Int) {
        bindFramebuffer.invoke(FRAMEBUFFER, framebuffer)
    }

    /** The colours of the bound framebuffer stay as they are; the clear colour left behind is the one VLC uses. */
    fun makeOpaque() {
        colorMask.invoke(0.toByte(), 0.toByte(), 0.toByte(), 1.toByte())
        clearColor.invoke(0f, 0f, 0f, 1f)
        clear.invoke(COLOR_BUFFER_BIT)
        colorMask.invoke(1.toByte(), 1.toByte(), 1.toByte(), 1.toByte())
    }

    fun deleteTexture(texture: Int) = delete(deleteTextures, texture)

    fun deleteFramebuffer(framebuffer: Int) = delete(deleteFramebuffers, framebuffer)

    fun flush() {
        flush.invoke()
    }

    fun finish() {
        finish.invoke()
    }
}

/** An EGL context with no surface of its own: it only ever draws into textures. */
internal class GlContext private constructor(val display: MemorySegment, private val api: GlApi, val context: MemorySegment) {
    val fences = Egl.extensions(display).containsAll(listOf("EGL_KHR_fence_sync", "EGL_KHR_wait_sync"))

    fun makeCurrent(): Boolean = Egl.makeCurrent(display, api, context)

    fun release() {
        Egl.makeCurrent(display, api, MemorySegment.NULL)
    }

    fun destroy() = Egl.destroyContext(display, context)

    companion object {
        private val needed = listOf("EGL_KHR_surfaceless_context", "EGL_KHR_no_config_context", "EGL_KHR_image_base", "EGL_KHR_gl_texture_2D_image")

        fun create(display: MemorySegment, api: GlApi): GlContext? {
            val missing = needed - Egl.extensions(display)
            if (missing.isNotEmpty()) {
                System.err.println("kobplayer: the EGL display lacks $missing; no video")
                return null
            }
            val context = Egl.createContext(display, api).takeUnless { it == MemorySegment.NULL } ?: return null
            return GlContext(display, api, context)
        }
    }
}
