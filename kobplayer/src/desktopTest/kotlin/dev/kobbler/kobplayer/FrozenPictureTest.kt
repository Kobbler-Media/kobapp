package dev.kobbler.kobplayer

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A decoder that hung left the sound playing over a still picture until the viewer closed the
 * title and started it again. The player does that itself, where they were.
 */
class FrozenPictureTest {

    private val stuck = CountDownLatch(1)

    @AfterTest
    fun unstick() = stuck.countDown()

    private fun DesktopPlayer.glitch(kind: PlaybackGlitch.Kind = PlaybackGlitch.Kind.PictureFrozen) =
        report(PlaybackGlitch(kind, currentMs.value, "test", emptyList()))

    private suspend fun DesktopPlayer.playing(resource: String, atMs: Long = 0) {
        load(MediaSource.Url(resourceUrl(resource)))
        currentMs.await("$resource under way") { it > 300 }
        if (atMs > 0) {
            seekTo(atMs)
            currentMs.await("playing on from the seek") { it > atMs + 300 }
        }
    }

    private suspend fun DesktopPlayer.reopens(): Boolean =
        withTimeoutOrNull(1_000) { while (state.value != PlayerState.LOADING) delay(1) } != null

    private suspend fun DesktopPlayer.playsOnFrom(ms: Long) {
        val pictures = video!!.frameVersion
        state.await("playing again") { it == PlayerState.PLAYING }
        val at = currentMs.await("the clock moving again") { it > ms }
        assertTrue(at < ms + 3_000, "froze at $ms, reopened at $at")
        val seen = pictures.intValue
        val shown = withTimeoutOrNull(10_000) { while (pictures.intValue <= seen + 2) delay(20) }
        assertNotNull(shown, "no new pictures after the reopen")
    }

    @Test
    fun `a frozen picture reopens the title where it was`() = withPlayer { player ->
        player.playing("noise_176x100_20s.mkv", atMs = 10_000)
        val frozenAt = player.currentMs.value
        player.glitch()
        assertTrue(player.reopens(), "left the picture frozen")
        player.playsOnFrom(frozenAt)
    }

    @Test
    fun `a stop stuck on the hung decoder does not hold up the reopen`() = withPlayer { player ->
        player.playing("noise_176x100_20s.mkv", atMs = 10_000)
        val frozenAt = player.currentMs.value
        val started = CountDownLatch(1)
        player.vlc {
            started.countDown()
            try {
                stuck.await()
            } catch (_: InterruptedException) {
            }
        }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        player.glitch()
        assertTrue(player.reopens(), "left the picture frozen")
        player.playsOnFrom(frozenAt)
    }

    @Test
    fun `the subtitle choice survives the reopen`() {
        listOf(true, false).forEach { on ->
            withPlayer { player ->
                player.playing("red_176x100_subtitled.mkv")
                val track = player.subtitleTracks.await("the subtitle track") { it.isNotEmpty() }.first()
                player.selectSubtitleTrack(track.takeIf { on })
                delay(200)
                player.glitch()
                assertTrue(player.reopens())
                player.state.await("playing again") { it == PlayerState.PLAYING }
                player.subtitleTracks.await("the subtitle track again") { it.isNotEmpty() }
                delay(500)
                assertEquals(track.id.takeIf { on }, player.selectedSubtitleTrack.value?.id, "subtitles on: $on")
            }
        }
    }

    @Test
    fun `a title that keeps freezing is left to play its sound`() = withPlayer { player ->
        player.playing("noise_176x100_20s.mkv")
        repeat(MaxFrozenReopens) {
            player.glitch()
            assertTrue(player.reopens(), "reopen ${it + 1}")
            player.state.await("playing again") { state -> state == PlayerState.PLAYING }
        }
        player.glitch()
        assertTrue(!player.reopens(), "reopened for good")

        player.playing("red_176x100_subtitled.mkv")
        player.glitch()
        assertTrue(player.reopens(), "the next title paid for the last one's freezes")
    }

    @Test
    fun `other glitches leave the title alone`() = withPlayer { player ->
        player.playing("noise_176x100_20s.mkv")
        (PlaybackGlitch.Kind.entries - PlaybackGlitch.Kind.PictureFrozen).forEach { kind ->
            player.glitch(kind)
            assertTrue(!player.reopens(), "$kind reopened the title")
        }
    }
}
