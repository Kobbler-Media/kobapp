package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertFalse

/** PLAYING arrives while the decoder is still working toward a picture; the trace is about the picture. */
class PlaybackTraceFrameTest {

    @Test
    fun `a start's trace closes on its first picture, not on PLAYING`() = runBlocking {
        val gps = GlobalPlayerState().apply {
            mediaType = "movie"
            mediaId = "m1"
        }
        val player = FakePlayer()
        val watch = launch(Dispatchers.Default) { gps.watchPlayback(player, KobblerApi(HttpClient(), "http://127.0.0.1:1", "token")) }
        try {
            while (gps.startRequests.subscriptionCount.value < 2) delay(10)
            PlaybackTrace.begin("frame probe")
            gps.startRequests.emit(Unit)
            player.state.value = PlayerState.PLAYING
            delay(500)
            assertFalse(PlaybackTrace.last.orEmpty().startsWith("frame probe"), "closed before any picture: ${PlaybackTrace.last}")
            player.positionReported.value = true
            withTimeout(5_000) { while (!PlaybackTrace.last.orEmpty().startsWith("frame probe")) delay(10) }
        } finally {
            watch.cancel()
        }
    }
}
