package dev.kobbler.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.runUiTest
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.PlayerConfig
import dev.kobbler.kobplayer.PlayerEngine
import dev.kobbler.kobplayer.rememberBuiltPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlayerRebuildTest {

    private val vlc = PlayerConfig(engine = PlayerEngine.Vlc)
    private val mpv = PlayerConfig(engine = PlayerEngine.Mpv)

    @Test
    fun `another engine builds a new player and releases the old one`() = runUiTest {
        val built = mutableListOf<Pair<PlayerConfig, FakePlayer>>()
        var config by mutableStateOf(vlc)
        var shown by mutableStateOf(true)
        var player: Player? = null
        setContent {
            if (shown) player = rememberBuiltPlayer(config, Dispatchers.Default) { c -> FakePlayer().also { built += c to it } }
        }
        waitUntil { player != null }
        val first = player

        config = mpv
        waitUntil { player != null && player !== first }
        assertEquals(listOf(vlc, mpv), built.map { it.first })
        assertNotSame(first, player)
        assertTrue(built[0].second.released, "the old engine's player was left running")
        assertSame(built[1].second, player)
        assertTrue(!built[1].second.released)

        shown = false
        waitForIdle()
        assertTrue(built[1].second.released, "leaving did not release the player")
    }

    @Test
    fun `a player still being built when the engine changes again is released`() = runUiTest {
        val slow = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val first = FakePlayer()
        val second = FakePlayer()
        var config by mutableStateOf(vlc)
        var player: Player? = null
        setContent {
            player = rememberBuiltPlayer(config, Dispatchers.Default) { c ->
                if (c == vlc) { started.complete(Unit); slow.await(); first } else second
            }
        }
        waitUntil { started.isCompleted }
        config = mpv
        waitForIdle()
        slow.complete(Unit)
        waitUntil { player === second }
        waitUntil { first.released }
        assertTrue(!second.released)
    }
}
