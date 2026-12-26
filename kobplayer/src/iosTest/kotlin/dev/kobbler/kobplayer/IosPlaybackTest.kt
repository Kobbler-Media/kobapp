@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import platform.Foundation.NSDate
import platform.Foundation.NSDefaultRunLoopMode
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRunLoop
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runMode
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Sound only: a test binary has no window to draw in. */
class IosPlaybackTest {

    @Test
    fun mpvPlaysPausesAndSeeks() = playsPausesAndSeeks { IosMpvPlayer(it, PlayerConfig(audioOnly = true, verboseLogging = true, engine = PlayerEngine.Mpv)) }

    @Test
    fun vlcPlaysPausesAndSeeks() = playsPausesAndSeeks { IosPlayer(it, PlayerConfig(audioOnly = true)) }

    @Test
    fun onlyVlcSaysItOpensDiscs() {
        assertEquals(listOf("bluray"), deviceDiscFormats(PlayerEngine.Vlc))
        assertEquals(emptyList(), deviceDiscFormats(PlayerEngine.Mpv))
        assertEquals(listOf(PlayerEngine.Vlc), PlayerEngine.entries.filter(::playsDiscMenus))
    }

    @Test
    fun aDiscRunsItsOwnMenus() {
        val discs = NSProcessInfo.processInfo.environment["KOBPLAYER_MENU_DISCS"] ?: return println("no menu discs")
        offMain { step ->
            val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
            val player = IosPlayer(scope.coroutineContext, PlayerConfig(audioOnly = true))
            try {
                step("loading")
                player.load(MediaSource.Url("file://$discs/hdmv-popup.iso", disc = DiscStart.Menus))
                player.playsPast(500)
                step("opening the popup")
                player.sendDiscKey(DiscKey.PopupMenu)
                player.discMenu.first { it == DiscMenu.Showing }
                step("closing the popup")
                player.sendDiscKey(DiscKey.PopupMenu)
                player.discMenu.first { it == DiscMenu.Hidden }
            } finally {
                player.release()
                scope.cancel()
            }
        }
    }

    private fun playsPausesAndSeeks(build: (CoroutineContext) -> Player) = offMain { step ->
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        step("building")
        val player = build(scope.coroutineContext)
        try {
            step("loading")
            player.load(MediaSource.Url("file://${silentWav(seconds = 20)}"))
            player.playsPast(500)
            assertTrue(player.durationMs.value in 19_900..20_100, "duration ${player.durationMs.value}")
            step("pausing")
            player.pause()
            player.state.first { it == PlayerState.PAUSED }
            step("seeking")
            player.seekTo(10_000)
            player.play()
            player.playsPast(10_500)
            assertEquals(PlayerState.PLAYING, player.state.value)
            step("releasing")
        } finally {
            player.release()
            scope.cancel()
        }
    }

    private suspend fun Player.playsPast(ms: Long) {
        combine(currentMs, error) { now, error -> error?.let { throw it } ?: now }.first { it > ms }
    }

    /** Runs [block] with the main run loop turning as in an app, and fails at the step it hangs in. */
    private fun offMain(block: suspend ((String) -> Unit) -> Unit) {
        val step = MutableStateFlow("starting")
        val result = CoroutineScope(Dispatchers.Default).async { runCatching { block { step.value = it } } }
        val started = TimeSource.Monotonic.markNow()
        while (!result.isCompleted) {
            if (started.elapsedNow() > 40.seconds) fail("stuck ${step.value}")
            NSRunLoop.mainRunLoop.runMode(NSDefaultRunLoopMode, beforeDate = NSDate.dateWithTimeIntervalSinceNow(0.05))
        }
        @OptIn(ExperimentalCoroutinesApi::class)
        result.getCompleted().getOrThrow()
    }

    private fun silentWav(seconds: Int): String {
        val rate = 8_000
        val length = seconds * rate * 2
        fun le(value: Int, bytes: Int) = ByteArray(bytes) { (value shr (8 * it)).toByte() }
        val wav = "RIFF".encodeToByteArray() + le(36 + length, 4) + "WAVEfmt ".encodeToByteArray() +
            le(16, 4) + le(1, 2) + le(1, 2) + le(rate, 4) + le(rate * 2, 4) + le(2, 2) + le(16, 2) +
            "data".encodeToByteArray() + le(length, 4) + ByteArray(length)
        val path = NSTemporaryDirectory() + "silence.wav"
        val file = fopen(path, "wb") ?: error("cannot write $path")
        wav.usePinned { fwrite(it.addressOf(0), 1.convert(), wav.size.convert(), file) }
        fclose(file)
        return path
    }
}
