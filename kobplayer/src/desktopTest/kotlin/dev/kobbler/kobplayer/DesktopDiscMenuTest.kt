package dev.kobbler.kobplayer

class VlcDiscMenuTest : DiscMenuCases() {
    override fun withEngine(timeoutMs: Long, block: suspend (DesktopVideoPlayer) -> Unit) = withPlayer(timeoutMs = timeoutMs, block = block)
}

class MpvDiscMenuTest : DiscMenuCases() {
    override fun withEngine(timeoutMs: Long, block: suspend (DesktopVideoPlayer) -> Unit) = withMpvPlayer(timeoutMs = timeoutMs, block = block)
}
