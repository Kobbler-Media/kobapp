package dev.kobbler.kobplayer

actual fun videoDecoderChoices(): List<VideoDecoderChoice> = emptyList()

actual fun deviceDecodesInterlaced(engine: PlayerEngine): Boolean = true

// Never asked: the web build's capabilities come from browserCapabilities().
actual fun deviceHdrFormats(): List<String> = emptyList()

actual fun deviceMaxVideoHeight(): Int? = null

actual fun deviceDiscFormats(engine: PlayerEngine): List<String> = emptyList()

actual fun playerEngines(): List<PlayerEngine> = listOf(PlayerEngine.Vlc)
