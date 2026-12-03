package dev.kobbler.kobplayer

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BOOLEAN
import java.lang.foreign.ValueLayout.JAVA_LONG

private val getStats = LibVlc.function("libvlc_media_get_stats", JAVA_BOOLEAN, ADDRESS, ADDRESS)

// i_read_bytes, the first field of libvlc_media_stats_t.
internal fun MemorySegment.inputBytesRead(): Long {
    val media = LibVlc.playerGetMedia.invoke(this) as MemorySegment
    if (media == MemorySegment.NULL) return 0
    return try {
        Arena.ofConfined().use { arena -> arena.allocate(256).also { getStats.invoke(media, it) }.get(JAVA_LONG, 0) }
    } finally {
        LibVlc.mediaRelease.invoke(media)
    }
}

internal fun MemorySegment.inputState(): VlcInputState = vlcInputState(LibVlc.playerGetState.invoke(this) as Int)
