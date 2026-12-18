package dev.kobbler.kobplayer

actual fun videoDecoderChoices(): List<VideoDecoderChoice> = emptyList()

// mpv deinterlaces itself, in software where the decoder cannot be trusted with fields (mpvHwdec).
actual fun deviceDecodesInterlaced(engine: PlayerEngine): Boolean = when (engine) {
    PlayerEngine.Vlc -> DeviceFieldDecode.current != FieldDecodeVerdict.HardwareEmitsNothing
    PlayerEngine.Mpv -> true
}

actual fun deviceHdrFormats(): List<String> = DisplayHdr.formats()

// kobmpv is built without libbluray: the server remuxes a disc's title for it.
actual fun deviceDiscFormats(engine: PlayerEngine): List<String> = when (engine) {
    PlayerEngine.Vlc -> listOf("bluray")
    PlayerEngine.Mpv -> emptyList()
}

actual fun playerEngines(): List<PlayerEngine> = listOf(PlayerEngine.Vlc, PlayerEngine.Mpv)
