package dev.kobbler.kobplayer

import java.lang.foreign.MemorySegment

/** The libvlc_media_player_t behind a desktop player, for libVLC calls of your own through java.lang.foreign. */
val NativePlayer.LibVlc.vlcPlayer: MemorySegment
    get() = player as MemorySegment

/** The libvlc_instance_t the player was made from. */
val NativePlayer.LibVlc.vlcLib: MemorySegment
    get() = libVLC as MemorySegment
