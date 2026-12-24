package dev.kobbler.kobplayer

import kotlinx.coroutines.delay
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Discs run their own menus, by key and by mouse. The discs come from -Pkobplayer.menuDiscs, and a libvlc that runs BD-J from -Pkobvlc.linux. */
class DesktopDiscMenuTest {

    private val patience = 60_000L

    private fun withDisc(name: String, width: Int = 1280, height: Int = 720, block: suspend (DesktopPlayer) -> Unit) {
        val disc = System.getProperty("kobplayer.menuDiscs")?.let { File(it, "$name.iso") }
        assumeTrue("no $name disc", disc?.isFile == true)
        withPlayer(timeoutMs = patience) { player ->
            player.video!!.reportSize(width, height)
            player.setMuted(true)
            player.load(MediaSource.Url(disc!!.toURI().toString(), disc = DiscStart.Menus))
            block(player)
        }
    }

    // Where the BD-J discs' buttons are, on a 1920 by 1080 picture.
    private fun Bitmap.isYellow(x: Int, y: Int) = getColor(x * width / 1920, y * height / 1080).let { c ->
        (c shr 16 and 0xff) > 200 && (c shr 8 and 0xff) > 150 && (c and 0xff) < 100
    }

    private fun DesktopPlayer.awaitYellow(what: String, x: Int, y: Int) =
        assertNotNull(awaitFrame(video!!) { it.isYellow(x, y) }, "$what: not lit at $x,$y")

    @Test
    fun `BD-J graphics show and a key moves the highlight`() = withDisc("bdj-awt") { player ->
        player.awaitYellow("the first cell", 300, 190)
        player.sendDiscKey(DiscKey.Right)
        player.awaitYellow("the second cell", 500, 190)
    }

    @Test
    fun `a disc without video plays, with a picture and no clock`() = withDisc("bdj-awt") { player ->
        player.awaitYellow("the first cell", 300, 190)
        player.pictureShown.await("the menu counts as a picture") { it }
        player.state.await("playing") { it == PlayerState.PLAYING }
        delay(1_000)
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertEquals(false, player.isBuffering.value)
        assertEquals(0L to 0L, player.currentMs.value to player.durationMs.value)
    }

    @Test
    fun `a menu says when it is on screen`() = withDisc("hdmv-popup") { player ->
        player.discMenu.await("the film first") { it == DiscMenu.Hidden }
        player.currentMs.await("the film under way") { it > 500 }
        player.sendDiscKey(DiscKey.PopupMenu)
        player.discMenu.await("the popup") { it == DiscMenu.Showing }
        player.sendDiscKey(DiscKey.PopupMenu)
        player.discMenu.await("the popup closed") { it == DiscMenu.Hidden }
        player.sendDiscKey(DiscKey.TopMenu)
        player.discMenu.await("the top menu") { it == DiscMenu.Showing }
    }

    @Test
    fun `a still under a menu is not a stalled player`() = withDisc("hdmv-stills") { player ->
        player.discMenu.await("the menu") { it == DiscMenu.Showing }
        delay(FROZEN_DEAD_MS + 2_000)
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertEquals(false, player.isBuffering.value)
    }
}
