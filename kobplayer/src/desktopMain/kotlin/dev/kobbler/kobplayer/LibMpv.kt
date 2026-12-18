package dev.kobbler.kobplayer

import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG

internal fun bundledLibMpvDir(): File? =
    listOfNotNull(
        System.getProperty("kobplayer.libmpv.dir"),
        System.getProperty("compose.application.resources.dir")?.let { "$it/libmpv/lib" },
        ProcessHandle.current().info().command().orElse(null)?.let { "${File(it).parent}/libmpv/lib" },
    )
        .map(::File)
        .firstOrNull { File(it, "libmpv.so.2").isFile }

/** libmpv's client and render API (mpv/client.h, mpv/render.h), as kobmpv builds it for Linux. */
internal object LibMpv {
    private val lib: SymbolLookup = SymbolLookup.libraryLookup(
        bundledLibMpvDir()?.let { File(it, "libmpv.so.2").path } ?: "libmpv.so.2",
        Arena.global(),
    )

    private val create = lib.function("mpv_create", ADDRESS)

    // Lets bd://mpls/N/http(s)://… read a Blu-ray image over HTTP (kobmpv's common/kobmpv_bd.c).
    private val discIo: Unit by lazy {
        SymbolLookup.libraryLookup(
            bundledLibMpvDir()?.let { File(it, "libkobmpv-bd.so").path } ?: "libkobmpv-bd.so",
            Arena.global(),
        ).function("kobmpv_bd_install", null, ADDRESS).invoke(java.lang.foreign.MemorySegment.NULL)
        Unit
    }
    private val setlocale = java.lang.foreign.Linker.nativeLinker().defaultLookup().function("setlocale", ADDRESS, JAVA_INT, ADDRESS)
    private const val LC_NUMERIC = 1

    /** mpv refuses to start (NULL) under a locale whose decimal point isn't '.'. */
    fun newHandle(): java.lang.foreign.MemorySegment = Arena.ofConfined().use { arena ->
        discIo
        setlocale.invoke(LC_NUMERIC, arena.allocateFrom("C"))
        (create.invoke() as java.lang.foreign.MemorySegment).also { check(it != java.lang.foreign.MemorySegment.NULL) { "mpv_create failed" } }
    }
    val initialize = lib.function("mpv_initialize", JAVA_INT, ADDRESS)
    val terminateDestroy = lib.function("mpv_terminate_destroy", null, ADDRESS)
    val setOptionString = lib.function("mpv_set_option_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    val command = lib.function("mpv_command", JAVA_INT, ADDRESS, ADDRESS)
    val commandAsync = lib.function("mpv_command_async", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS)
    val getProperty = lib.function("mpv_get_property", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS)
    val getPropertyString = lib.function("mpv_get_property_string", ADDRESS, ADDRESS, ADDRESS)
    val setProperty = lib.function("mpv_set_property", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS)
    val setPropertyString = lib.function("mpv_set_property_string", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    val observeProperty = lib.function("mpv_observe_property", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, JAVA_INT)
    val requestLogMessages = lib.function("mpv_request_log_messages", JAVA_INT, ADDRESS, ADDRESS)
    val waitEvent = lib.function("mpv_wait_event", ADDRESS, ADDRESS, JAVA_DOUBLE)
    val wakeup = lib.function("mpv_wakeup", null, ADDRESS)
    val free = lib.function("mpv_free", null, ADDRESS)
    val errorString = lib.function("mpv_error_string", ADDRESS, JAVA_INT)

    val renderContextCreate = lib.function("mpv_render_context_create", JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    val renderContextSetUpdateCallback = lib.function("mpv_render_context_set_update_callback", null, ADDRESS, ADDRESS, ADDRESS)
    val renderContextUpdate = lib.function("mpv_render_context_update", JAVA_LONG, ADDRESS)
    val renderContextRender = lib.function("mpv_render_context_render", JAVA_INT, ADDRESS, ADDRESS)
    val renderContextReportSwap = lib.function("mpv_render_context_report_swap", null, ADDRESS)
    val renderContextFree = lib.function("mpv_render_context_free", null, ADDRESS)

    const val RENDER_PARAM_API_TYPE = 1
    const val RENDER_PARAM_OPENGL_INIT_PARAMS = 2
    const val RENDER_PARAM_OPENGL_FBO = 3
    const val RENDER_PARAM_FLIP_Y = 4
    const val RENDER_PARAM_DRM_DISPLAY_V2 = 16
    const val RENDER_UPDATE_FRAME = 1L
}
