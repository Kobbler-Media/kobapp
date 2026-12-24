package dev.kobbler.kobplayer

import android.os.Looper
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.Timeline
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** Seeks from the media session (remote FF/RW, Assistant, cast) reach the player once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Media3PlayerAdapterTest {

    private val cases = listOf<Pair<String, (Media3PlayerAdapter) -> Unit>>(
        "seek to" to { it.seekTo(30_000) },
        "fast forward" to { it.seekForward() },
        "rewind" to { it.seekBack() },
    )

    @Test
    fun `media session seeks reach the player`() {
        val failures = cases.mapNotNull { (name, seek) ->
            val sought = mutableListOf<Long>()
            val adapter = Media3PlayerAdapter(
                StubPlayer().player,
                positionMs = { 60_000 },
                durationMs = { 600_000 },
                seekPlayerTo = { sought += it },
                seekBackIncrementMs = { 10_000 },
                seekForwardIncrementMs = { 10_000 },
            )
            val outcome = runCatching { seek(adapter) }.exceptionOrNull()
            adapter.cleanup()
            when {
                outcome != null -> "$name: ${outcome::class.simpleName}"
                sought.size != 1 -> "$name: sought $sought"
                else -> null
            }
        }
        assertEquals(emptyList(), failures)
    }

    @Test
    fun `next and previous go to another episode where there is one`() {
        val went = mutableListOf<String>()
        val adapter = Media3PlayerAdapter(StubPlayer().player, seekPlayerTo = { went += "seek" }, next = { { went += "next" } })
        adapter.seekToNext()
        adapter.seekToPrevious()
        assertEquals(listOf("next"), went)
        assertEquals(false, adapter.isCommandAvailable(Media3Player.COMMAND_SEEK_TO_PREVIOUS))
        adapter.cleanup()
    }

    // A channel's length grows with every packet; republishing each step floods the system's
    // session and Bluetooth with updates. The periodic sync carries the growth instead.
    @Test
    fun `only a length becoming known or unknown republishes the session`() {
        val stub = StubPlayer()
        val adapter = Media3PlayerAdapter(stub.player)
        var timelines = 0
        adapter.addListener(object : Media3Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) { timelines++ }
        })
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        stub.duration.value = 10_000
        looper.idle()
        repeat(30) {
            stub.duration.value += 1_000
            looper.idle()
        }
        adapter.cleanup()
        assertEquals(1, timelines)
    }
}
