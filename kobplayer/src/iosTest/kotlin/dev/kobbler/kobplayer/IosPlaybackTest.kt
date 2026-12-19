@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.Foundation.NSTemporaryDirectory
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sound only: a test binary has no window to draw in, and holds the main thread UIKit needs. */
class IosPlaybackTest {

    @Test
    fun mpvPlaysPausesAndSeeks() = playsPausesAndSeeks { IosMpvPlayer(it, PlayerConfig(audioOnly = true, engine = PlayerEngine.Mpv)) }

    @Test
    fun vlcPlaysPausesAndSeeks() = playsPausesAndSeeks { IosPlayer(it, PlayerConfig(audioOnly = true)) }

    private fun playsPausesAndSeeks(build: (kotlin.coroutines.CoroutineContext) -> Player) {
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val player = build(scope.coroutineContext)
        try {
            runBlocking {
                withTimeout(30_000) {
                    player.load(MediaSource.Url("file://${silentWav(seconds = 20)}"))
                    player.currentMs.first { it > 500 }
                    assertTrue(player.durationMs.value in 19_900..20_100, "duration ${player.durationMs.value}")
                    player.pause()
                    player.state.first { it == PlayerState.PAUSED }
                    player.seekTo(10_000)
                    player.play()
                    player.currentMs.first { it > 10_500 }
                    assertEquals(PlayerState.PLAYING, player.state.value)
                }
            }
        } finally {
            player.release()
            scope.cancel()
        }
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
