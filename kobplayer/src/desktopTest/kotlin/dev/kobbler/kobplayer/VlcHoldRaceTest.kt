package dev.kobbler.kobplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals

/** libVLC's events and the command lane run on two threads: each test puts one in the middle of the other. */
class VlcHoldRaceTest {

    private enum class Hold(val ask: FakeVlcPlayer.() -> Unit, val release: FakeVlcPlayer.() -> Unit) {
        Pause({ pause() }, {}),
        Preload({ setPreloading(true) }, { setPreloading(false) }),
    }

    private fun assertPlaysAfterEachHold(race: FakeVlcPlayer.(Hold) -> Unit) {
        val ended = Hold.entries.associateWith { hold ->
            withFakePlayer { player ->
                player.open()
                hold.ask(player)
                player.settle()
                player.canPause()
                player.race(hold)
                player.settle()
                player.states.value to player.vlc.pauses.last()
            }
        }
        assertEquals(Hold.entries.associateWith { PlayerState.PLAYING to false }, ended)
    }

    private fun <T> withFakePlayer(block: (FakeVlcPlayer) -> T): T {
        val scope = Dispatchers.Default + SupervisorJob()
        val player = FakeVlcPlayer(scope)
        return try {
            block(player)
        } finally {
            player.release()
            scope.cancel()
        }
    }

    private fun FakeVlcPlayer.open() {
        load(MediaSource.Url("file:///a.mkv"))
        settle()
        opening()
    }

    private fun FakeVlcPlayer.playNow(hold: Hold) {
        hold.release(this)
        play()
        settle()
    }

    @Test
    fun `a play in the middle of a buffering report is not undone by it`() = assertPlaysAfterEachHold { hold ->
        playing()
        settle()
        states.afterRead = { playNow(hold) }
        buffering(0.5f)
        buffering(1f)
    }

    @Test
    fun `a play before a held title reads as paused plays it`() = assertPlaysAfterEachHold { hold ->
        states.beforeWrite = { playNow(hold) }
        playing()
    }

    @Test
    fun `a pause holds a title that becomes pausable and plays in the middle of it`() = withFakePlayer { player ->
        player.open()
        player.pausables.afterRead = {
            player.canPause()
            player.playing()
        }
        player.pause()
        player.settle()
        player.settle()
        assertEquals(PlayerState.PAUSED, player.states.value)
        assertEquals(listOf(true), player.vlc.pauses.distinct())
    }

    @Test
    fun `a disc that plays on by itself ends the viewer's pause`() = withFakePlayer { player ->
        player.load(MediaSource.Url("file:///a.iso", disc = DiscStart.Menus))
        player.settle()
        player.opening()
        player.canPause()
        player.pause()
        player.settle()
        player.settle()
        player.playing()
        assertEquals(PlayerState.PAUSED, player.states.value, "opened held")
        player.picture()
        player.settle()
        player.playing()
        player.settle()
        assertEquals(PlayerState.PLAYING to true, player.states.value to player.vlc.pauses.last())
        player.playing()
        player.settle()
        assertEquals(PlayerState.PLAYING, player.states.value, "nothing holds it any more")
    }

    @Test
    fun `a load in the middle of the last title's report is not undone by it`() = listOf<Pair<String, FakeVlcPlayer.() -> Unit>>(
        "buffered" to { buffering(1f) },
        "position" to { position(2_000) },
    ).forEach { (name, report) ->
        withFakePlayer { player ->
            player.open()
            player.playing()
            player.buffering(0.5f)
            assertEquals(PlayerState.BUFFERING, player.states.value, name)
            player.states.afterRead = { player.load(MediaSource.Url("file:///b.mkv")) }
            player.report()
            assertEquals(PlayerState.LOADING, player.states.value, name)
        }
    }
}
