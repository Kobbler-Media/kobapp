package dev.kobbler.kobplayer

import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemoryLayout.PathElement.groupElement
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BOOLEAN
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.util.concurrent.ConcurrentHashMap

private val linker = Linker.nativeLinker()

private fun descriptor(result: MemoryLayout?, args: Array<out MemoryLayout>) =
    if (result == null) FunctionDescriptor.ofVoid(*args) else FunctionDescriptor.of(result, *args)

// A native image links only the call shapes listed in META-INF/native-image/.../reachability-metadata.json;
// these record every shape made, so a test can hold that list to the code.
internal val downcallShapes: MutableSet<FunctionDescriptor> = ConcurrentHashMap.newKeySet()
internal val upcallShapes: MutableSet<FunctionDescriptor> = ConcurrentHashMap.newKeySet()

internal fun SymbolLookup.function(name: String, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle =
    downcall(find(name).orElseThrow { UnsatisfiedLinkError(name) }, result, *args)

internal fun downcall(address: MemorySegment, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle {
    val descriptor = descriptor(result, args)
    downcallShapes += descriptor
    return linker.downcallHandle(address, descriptor)
}

/**
 * A C function pointer to [owner]'s method [name], for as long as the process runs. [lookup] is
 * the owner's own, so the method can stay private.
 */
internal fun upcall(lookup: MethodHandles.Lookup, owner: Any, name: String, result: MemoryLayout?, vararg args: MemoryLayout): MemorySegment {
    val descriptor = descriptor(result, args)
    upcallShapes += descriptor
    val target = lookup.findVirtual(owner.javaClass, name, descriptor.toMethodType()).bindTo(owner)
    return linker.upcallStub(target, descriptor, Arena.global())
}

// An exception escaping an upcall takes the whole process down with it.
internal inline fun guarded(block: () -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        e.printStackTrace()
    }
}

internal fun MemorySegment.cString(): String? = if (this == MemorySegment.NULL) null else reinterpret(Long.MAX_VALUE).getString(0)

internal fun bundledLibVlcDir(): File? =
    listOfNotNull(
        System.getProperty("kobplayer.libvlc.dir"),
        System.getProperty("compose.application.resources.dir")?.let { "$it/libvlc/lib" },
        // A native image has no resources dir property: the bundle sits beside the executable.
        ProcessHandle.current().info().command().orElse(null)?.let { "${File(it).parent}/libvlc/lib" },
    )
        .map(::File)
        .firstOrNull { it.isDirectory }

/**
 * libVLC 4's C API, as the libvlc kobvlc builds (github.com/Kobbler-Media/kobvlc) has it.
 * Distributions ship VLC 3, whose API this is not: the bundled copy comes first, and a VLC on
 * the library path is only a fallback for hosts nothing is bundled for.
 */
internal object LibVlc {
    private val libc = linker.defaultLookup()

    private val library: SymbolLookup = bundledLibVlcDir()?.let { dir ->
        libc.function("setenv", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT).let { setenv ->
            Arena.ofConfined().use { arena ->
                setenv.invoke(arena.allocateFrom("VLC_PLUGIN_PATH"), arena.allocateFrom(File(dir, "vlc/plugins").path), 1)
            }
        }
        SymbolLookup.libraryLookup(File(dir, "libvlc.so").toPath(), Arena.global())
    } ?: SymbolLookup.libraryLookup(System.mapLibraryName("vlc"), Arena.global())

    fun function(name: String, result: MemoryLayout?, vararg args: MemoryLayout) = library.function(name, result, *args)

    val vsnprintf = libc.function("vsnprintf", JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS)

    private val new = function("libvlc_new", ADDRESS, JAVA_INT, ADDRESS)
    private val release = function("libvlc_release", null, ADDRESS)
    val logSet = function("libvlc_log_set", null, ADDRESS, ADDRESS, ADDRESS)
    val logUnset = function("libvlc_log_unset", null, ADDRESS)
    val logGetContext = function("libvlc_log_get_context", null, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    val logGetObject = function("libvlc_log_get_object", null, ADDRESS, ADDRESS, ADDRESS, ADDRESS)

    val mediaNewLocation = function("libvlc_media_new_location", ADDRESS, ADDRESS)
    val mediaAddOption = function("libvlc_media_add_option", null, ADDRESS, ADDRESS)
    val mediaRelease = function("libvlc_media_release", null, ADDRESS)

    val playerNew = function("libvlc_media_player_new", ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    val playerRelease = function("libvlc_media_player_release", null, ADDRESS)
    val playerSetMedia = function("libvlc_media_player_set_media", null, ADDRESS, ADDRESS)
    val playerGetMedia = function("libvlc_media_player_get_media", ADDRESS, ADDRESS)
    val playerPlay = function("libvlc_media_player_play", JAVA_INT, ADDRESS)
    val playerSetPause = function("libvlc_media_player_set_pause", null, ADDRESS, JAVA_INT)
    val playerStopAsync = function("libvlc_media_player_stop_async", JAVA_INT, ADDRESS)
    val playerGetState = function("libvlc_media_player_get_state", JAVA_INT, ADDRESS)
    val playerGetTime = function("libvlc_media_player_get_time", JAVA_LONG, ADDRESS)
    val playerSetTime = function("libvlc_media_player_set_time", JAVA_INT, ADDRESS, JAVA_LONG, JAVA_BOOLEAN)
    val playerSetRate = function("libvlc_media_player_set_rate", JAVA_INT, ADDRESS, JAVA_FLOAT)
    val playerSetChapter = function("libvlc_media_player_set_chapter", null, ADDRESS, JAVA_INT)
    val playerGetFullChapterDescriptions = function("libvlc_media_player_get_full_chapter_descriptions", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS)
    val chapterDescriptionsRelease = function("libvlc_chapter_descriptions_release", null, ADDRESS, JAVA_INT)

    val playerNavigate = function("libvlc_media_player_navigate", null, ADDRESS, JAVA_INT)
    val playerSetTitle = function("libvlc_media_player_set_title", null, ADDRESS, JAVA_INT)
    val playerGetTitle = function("libvlc_media_player_get_title", JAVA_INT, ADDRESS)
    val playerGetFullTitleDescriptions = function("libvlc_media_player_get_full_title_descriptions", JAVA_INT, ADDRESS, ADDRESS)
    val titleDescriptionsRelease = function("libvlc_title_descriptions_release", null, ADDRESS, JAVA_INT)

    val playerGetTracklist = function("libvlc_media_player_get_tracklist", ADDRESS, ADDRESS, JAVA_INT, JAVA_BOOLEAN)
    val playerGetSelectedTrack = function("libvlc_media_player_get_selected_track", ADDRESS, ADDRESS, JAVA_INT)
    val playerGetTrackFromId = function("libvlc_media_player_get_track_from_id", ADDRESS, ADDRESS, ADDRESS)
    val playerSelectTrack = function("libvlc_media_player_select_track", null, ADDRESS, ADDRESS)
    val playerUnselectTrackType = function("libvlc_media_player_unselect_track_type", null, ADDRESS, JAVA_INT)
    val tracklistCount = function("libvlc_media_tracklist_count", JAVA_LONG, ADDRESS)
    val tracklistAt = function("libvlc_media_tracklist_at", ADDRESS, ADDRESS, JAVA_LONG)
    val tracklistDelete = function("libvlc_media_tracklist_delete", null, ADDRESS)
    val trackRelease = function("libvlc_media_track_release", null, ADDRESS)

    val audioSetVolume = function("libvlc_audio_set_volume", JAVA_INT, ADDRESS, JAVA_INT)
    val audioSetMute = function("libvlc_audio_set_mute", null, ADDRESS, JAVA_INT)

    val videoSetOutputCallbacks = function(
        "libvlc_video_set_output_callbacks", JAVA_BOOLEAN,
        ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS,
    )
    val videoSetSpuDelay = function("libvlc_video_set_spu_delay", JAVA_INT, ADDRESS, JAVA_LONG)
    val videoSetAspectRatio = function("libvlc_video_set_aspect_ratio", null, ADDRESS, ADDRESS)
    const val FIT_LARGER = 2
    val videoSetDisplayFit = function("libvlc_video_set_display_fit", null, ADDRESS, JAVA_INT)
    val videoTakeSnapshot = function("libvlc_video_take_snapshot", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT)

    // kobvlc's libvlc adds this to pick the GPU, down to its render node, a player decodes on
    // (patches/vlc in github.com/Kobbler-Media/kobvlc).
    val videoSetDecoderDevice = function("libvlc_video_set_decoder_device", null, ADDRESS, ADDRESS, ADDRESS)

    fun new(options: List<String>): MemorySegment = Arena.ofConfined().use { arena ->
        val argv = arena.allocate(ADDRESS, options.size.toLong().coerceAtLeast(1))
        options.forEachIndexed { i, option -> argv.setAtIndex(ADDRESS, i.toLong(), arena.allocateFrom(option)) }
        (new.invoke(options.size, argv) as MemorySegment).takeUnless { it == MemorySegment.NULL }
            ?: error("libVLC did not start")
    }

    fun release(instance: MemorySegment) {
        release.invoke(instance)
    }
}

internal object LibVlcState {
    const val Opening = 1
    const val Playing = 2
    const val Paused = 3
    const val Stopped = 4
    const val Stopping = 5
    const val Error = 6
}

internal fun vlcInputState(state: Int): VlcInputState = when (state) {
    LibVlcState.Opening -> VlcInputState.Opening
    LibVlcState.Playing -> VlcInputState.Playing
    LibVlcState.Paused -> VlcInputState.Paused
    LibVlcState.Stopping -> VlcInputState.Stopping
    LibVlcState.Stopped -> VlcInputState.Stopped
    LibVlcState.Error -> VlcInputState.Error
    else -> VlcInputState.Idle
}

internal val VlcTrackType.libVlc: Int
    get() = when (this) {
        VlcTrackType.Audio -> 0
        VlcTrackType.Video -> 1
        VlcTrackType.Text -> 2
    }

internal object TrackLayout {
    private val layout = MemoryLayout.structLayout(
        JAVA_INT.withName("i_codec"),
        JAVA_INT.withName("i_original_fourcc"),
        JAVA_INT.withName("i_id"),
        JAVA_INT.withName("i_type"),
        JAVA_INT.withName("i_profile"),
        JAVA_INT.withName("i_level"),
        ADDRESS.withName("u"),
        JAVA_INT.withName("i_bitrate"),
        MemoryLayout.paddingLayout(4),
        ADDRESS.withName("psz_language"),
        ADDRESS.withName("psz_description"),
        ADDRESS.withName("psz_id"),
        JAVA_BOOLEAN.withName("id_stable"),
        MemoryLayout.paddingLayout(7),
        ADDRESS.withName("psz_name"),
        JAVA_BOOLEAN.withName("selected"),
        MemoryLayout.paddingLayout(7),
    )
    private val u = layout.byteOffset(groupElement("u"))
    private val id = layout.byteOffset(groupElement("psz_id"))
    private val name = layout.byteOffset(groupElement("psz_name"))

    private fun MemorySegment.track() = reinterpret(layout.byteSize())

    fun id(track: MemorySegment): String? = track.track().get(ADDRESS, id).cString()
    fun name(track: MemorySegment): String? = track.track().get(ADDRESS, name).cString()

    /** libvlc_video_track_t's picture size and sample aspect ratio, as the size it is shown at. */
    fun displaySize(videoTrack: MemorySegment): Pair<Int, Int>? {
        val video = videoTrack.track().get(ADDRESS, u).takeUnless { it == MemorySegment.NULL }?.reinterpret(16) ?: return null
        val (height, width) = video.get(JAVA_INT, 0) to video.get(JAVA_INT, 4)
        if (width <= 0 || height <= 0) return null
        return displaySize(width, height, video.get(JAVA_INT, 8), video.get(JAVA_INT, 12))
    }
}

/** libvlc_title_description_t: a length, a name and the flags. */
internal object TitleLayout {
    private const val Menu = 0x01
    private const val Interactive = 0x02

    fun isMenu(title: MemorySegment): Boolean = has(title, Menu)

    fun isInteractive(title: MemorySegment): Boolean = has(title, Interactive)

    private fun has(title: MemorySegment, flag: Int) = title.reinterpret(24).get(JAVA_INT, 16) and flag != 0
}

internal object ChapterLayout {
    fun read(chapter: MemorySegment): Chapter = chapter.reinterpret(24).let {
        Chapter(name = it.get(ADDRESS, 16).cString(), offsetMs = it.get(JAVA_LONG, 0) / 1000, durationMs = it.get(JAVA_LONG, 8) / 1000)
    }
}
