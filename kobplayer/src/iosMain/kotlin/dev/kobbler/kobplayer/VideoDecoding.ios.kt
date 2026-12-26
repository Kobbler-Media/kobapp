package dev.kobbler.kobplayer

actual fun videoDecoderChoices(): List<VideoDecoderChoice> = emptyList()

actual fun deviceDecodesInterlaced(engine: PlayerEngine): Boolean = true

// LibVLC tone-maps HDR itself, but never applies a Dolby Vision RPU.
actual fun deviceHdrFormats(): List<String> = listOf("hdr10", "hlg")

actual fun deviceMaxVideoHeight(): Int? = null

// kobmpv's iOS build reads no discs.
actual fun deviceDiscFormats(engine: PlayerEngine): List<String> =
    if (engine == PlayerEngine.Vlc) listOf("bluray") else emptyList()

actual fun playerEngines(): List<PlayerEngine> = listOf(PlayerEngine.Vlc)
