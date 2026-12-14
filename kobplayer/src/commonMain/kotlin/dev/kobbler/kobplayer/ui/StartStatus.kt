package dev.kobbler.kobplayer.ui

/**
 * A slow start, drawn under the title: [fraction] is how full the player's buffer is once
 * data reaches it (null while nothing has), [note] a word for a wait that has gone on.
 */
data class StartStatus(val fraction: Float?, val note: String? = null)
