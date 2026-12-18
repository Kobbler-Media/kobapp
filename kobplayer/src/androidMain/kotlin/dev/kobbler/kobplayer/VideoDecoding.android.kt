package dev.kobbler.kobplayer

actual fun videoDecoderChoices(): List<VideoDecoderChoice> = emptyList()

// mpv deinterlaces itself, in software where the decoder cannot be trusted with fields (mpvHwdec).
actual fun deviceDecodesInterlaced(engine: PlayerEngine): Boolean = when (engine) {
    PlayerEngine.Vlc -> DeviceFieldDecode.current != FieldDecodeVerdict.HardwareEmitsNothing
    PlayerEngine.Mpv -> true
}

actual fun deviceHdrFormats(): List<String> = DisplayHdr.formats()

actual fun deviceDiscFormats(engine: PlayerEngine): List<String> = listOf("bluray")

actual fun playerEngines(): List<PlayerEngine> = listOf(PlayerEngine.Vlc, PlayerEngine.Mpv)
