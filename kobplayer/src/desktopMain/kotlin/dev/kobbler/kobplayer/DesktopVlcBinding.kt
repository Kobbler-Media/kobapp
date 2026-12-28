package dev.kobbler.kobplayer

import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS

internal class DesktopVlcBinding(val player: MemorySegment) : VlcBinding {

    fun start(url: String, options: List<String>, device: DecoderDevice) = Arena.ofConfined().use { arena ->
        LibVlc.videoSetDecoderDevice.invoke(player, arena.allocateFrom(device.name), device.path?.let(arena::allocateFrom) ?: MemorySegment.NULL)
        val media = LibVlc.mediaNewLocation.invoke(arena.allocateFrom(url)) as MemorySegment
        check(media != MemorySegment.NULL) { "libVLC cannot open $url" }
        (options + device.vlcOptions).forEach { LibVlc.mediaAddOption.invoke(media, arena.allocateFrom(":$it")) }
        LibVlc.playerSetMedia.invoke(player, media)
        LibVlc.mediaRelease.invoke(media)
        LibVlc.playerPlay.invoke(player)
    }

    fun release() {
        LibVlc.playerStopAsync.invoke(player)
        LibVlc.playerRelease.invoke(player)
    }

    fun setVolume(volume: Int) {
        LibVlc.audioSetVolume.invoke(player, volume)
    }

    fun setMute(muted: Boolean) {
        LibVlc.audioSetMute.invoke(player, if (muted) 1 else 0)
    }

    fun snapshot(path: String) {
        File(path).absoluteFile.parentFile?.mkdirs()
        Arena.ofConfined().use { LibVlc.videoTakeSnapshot.invoke(player, 0, it.allocateFrom(path), 0, 0) }
    }

    /** The size the selected video track is shown at, or the first one's while none is selected. */
    fun videoDisplaySize(): Pair<Int, Int>? {
        val selected = LibVlc.playerGetSelectedTrack.invoke(player, VlcTrackType.Video.libVlc) as MemorySegment
        if (selected != MemorySegment.NULL) {
            return TrackLayout.displaySize(selected).also { LibVlc.trackRelease.invoke(selected) }
        }
        return withTracklist(VlcTrackType.Video) { list, count ->
            if (count == 0L) null else TrackLayout.displaySize(LibVlc.tracklistAt.invoke(list, 0L) as MemorySegment)
        }
    }

    // The UI already shaped the picture. Where it overhangs the output, VLC cuts it off there and
    // keeps its subtitles inside.
    fun coverOutput(pictureWidth: Int, pictureHeight: Int) = Arena.ofConfined().use {
        LibVlc.videoSetAspectRatio.invoke(player, it.allocateFrom("$pictureWidth:$pictureHeight"))
        LibVlc.videoSetDisplayFit.invoke(player, LibVlc.FIT_LARGER)
    }

    override val inputState: VlcInputState
        get() = vlcInputState(LibVlc.playerGetState.invoke(player) as Int)

    override val timeUs: Long get() = LibVlc.playerGetTime.invoke(player) as Long

    override fun play() {
        LibVlc.playerPlay.invoke(player)
    }

    override fun setPause(paused: Boolean) {
        LibVlc.playerSetPause.invoke(player, if (paused) 1 else 0)
    }

    override fun stop() {
        LibVlc.playerStopAsync.invoke(player)
    }

    override fun setTime(us: Long, fast: Boolean) {
        LibVlc.playerSetTime.invoke(player, us, fast)
    }

    override fun setRate(rate: Float) {
        LibVlc.playerSetRate.invoke(player, rate)
    }

    override fun setSubtitleDelay(us: Long) {
        LibVlc.videoSetSpuDelay.invoke(player, us)
    }

    override fun tracks(type: VlcTrackType): List<TrackInfo> = withTracklist(type) { list, count ->
        List(count.toInt()) { index ->
            val track = LibVlc.tracklistAt.invoke(list, index.toLong()) as MemorySegment
            TrackInfo(TrackLayout.id(track)!!, TrackLayout.name(track) ?: "Track ${index + 1}")
        }
    } ?: emptyList()

    override fun selectedTrackId(type: VlcTrackType): String? {
        val track = LibVlc.playerGetSelectedTrack.invoke(player, type.libVlc) as MemorySegment
        if (track == MemorySegment.NULL) return null
        return TrackLayout.id(track).also { LibVlc.trackRelease.invoke(track) }
    }

    override fun selectTrack(type: VlcTrackType, id: String) {
        val track = Arena.ofConfined().use { LibVlc.playerGetTrackFromId.invoke(player, it.allocateFrom(id)) as MemorySegment }
        if (track == MemorySegment.NULL) return
        LibVlc.playerSelectTrack.invoke(player, track)
        LibVlc.trackRelease.invoke(track)
    }

    override fun deselect(type: VlcTrackType) {
        LibVlc.playerUnselectTrackType.invoke(player, type.libVlc)
    }

    override fun chapters(): List<Chapter> = Arena.ofConfined().use { arena ->
        val out = arena.allocate(ADDRESS)
        val count = (LibVlc.playerGetFullChapterDescriptions.invoke(player, -1, out) as Int).coerceAtLeast(0)
        val array = out.get(ADDRESS, 0)
        if (array == MemorySegment.NULL) return emptyList()
        val chapters = array.reinterpret(ADDRESS.byteSize() * count)
        List(count) { ChapterLayout.read(chapters.getAtIndex(ADDRESS, it.toLong())) }
            .also { LibVlc.chapterDescriptionsRelease.invoke(array, count) }
    }

    override fun setChapter(index: Int) {
        LibVlc.playerSetChapter.invoke(player, index)
    }

    override fun menuShowing(): Boolean = titleIs(LibVlc.playerGetTitle.invoke(player) as Int, TitleLayout::isMenu)

    override fun topMenuCallable(): Boolean = titleIs(TopMenuTitle, TitleLayout::isInteractive)

    private fun titleIs(index: Int, test: (MemorySegment) -> Boolean): Boolean = Arena.ofConfined().use { arena ->
        val out = arena.allocate(ADDRESS)
        val count = LibVlc.playerGetFullTitleDescriptions.invoke(player, out) as Int
        val array = out.get(ADDRESS, 0)
        if (array == MemorySegment.NULL) return false
        val titles = array.reinterpret(ADDRESS.byteSize() * count)
        val passes = index in 0..<count && test(titles.getAtIndex(ADDRESS, index.toLong()))
        LibVlc.titleDescriptionsRelease.invoke(array, count)
        passes
    }

    override fun navigate(mode: Int) {
        LibVlc.playerNavigate.invoke(player, mode)
    }

    override fun setTitle(index: Int) {
        LibVlc.playerSetTitle.invoke(player, index)
    }

    // A stuck call is asked to come unstuck by an interrupt; a stop waiting it out just goes on waiting.
    override fun sleep(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }

    private fun <R> withTracklist(type: VlcTrackType, read: (list: MemorySegment, count: Long) -> R): R? {
        val list = LibVlc.playerGetTracklist.invoke(player, type.libVlc, false) as MemorySegment
        if (list == MemorySegment.NULL) return null
        return try {
            read(list, LibVlc.tracklistCount.invoke(list) as Long)
        } finally {
            LibVlc.tracklistDelete.invoke(list)
        }
    }
}
