package dev.kobbler.kobplayer

import kotlinx.coroutines.delay
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Discs run their own menus, by key and by mouse, the same with either engine. The discs come from -Pkobplayer.menuDiscs. */
abstract class DiscMenuCases {

    private val patience = 60_000L

    internal abstract fun withEngine(timeoutMs: Long, block: suspend (DesktopVideoPlayer) -> Unit)

    private fun withDisc(name: String, width: Int = 1280, height: Int = 720, block: suspend (DesktopVideoPlayer) -> Unit) {
        val disc = System.getProperty("kobplayer.menuDiscs")?.let { File(it, "$name.iso") }
        assumeTrue("no $name disc", disc?.isFile == true)
        RangeServer(disc!!).use { server ->
            withEngine(patience) { player ->
                player.video!!.reportSize(width, height)
                player.setMuted(true)
                player.load(MediaSource.Url(server.url, disc = DiscStart.Menus))
                block(player)
            }
        }
    }

    // Where the BD-J discs' buttons are, on a 1920 by 1080 picture.
    private fun Bitmap.isYellow(x: Int, y: Int) = getColor(x * width / 1920, y * height / 1080).let { c ->
        (c shr 16 and 0xff) > 200 && (c shr 8 and 0xff) > 150 && (c and 0xff) < 100
    }

    private fun DesktopVideoPlayer.awaitYellow(what: String, x: Int, y: Int) =
        assertNotNull(awaitFrame(video!!) { it.isYellow(x, y) }, "$what: not lit at $x,$y")

    @Test
    fun `BD-J graphics show and a key moves the highlight`() = withDisc("bdj-awt") { player ->
        player.awaitYellow("the first cell", 300, 190)
        player.sendDiscKey(DiscKey.Right)
        player.awaitYellow("the second cell", 500, 190)
    }

    @Test
    fun `a half-transparent menu leaves the picture opaque`() = withDisc("bdj-blend") { player ->
        player.awaitYellow("the bar", 1700, 870)
        val panel = assertNotNull(awaitFrame(player.video!!)).let { it.getColor(150 * it.width / 1920, 150 * it.height / 1080) }
        assertEquals(255, panel ushr 24, "#%08x".format(panel))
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
    fun `the mouse points at and clicks what is under it on a letterboxed picture`() = withDisc("hdmv-pages") { player ->
        val (width, height) = 1000 to 1000
        fun point(x: Int, y: Int, press: Boolean) =
            player.pointDiscAt(x / 1920f * width, (height - width * 9 / 16) / 2f + y / 1080f * width * 9 / 16, width, height, null, press)
        player.awaitYellow("PLAY", 240, 400)
        point(400, 600, press = false)
        player.awaitYellow("SETUP", 240, 600)
        point(400, 500, press = true)
        player.awaitYellow("the first scene", 200, 400)
    }

    @Test
    fun `a page slides in and reaches its buttons over a quiet background`() = withDisc("hdmv-pages") { player ->
        player.discMenu.await("the menu") { it == DiscMenu.Showing }
        player.awaitYellow("PLAY", 240, 400)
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
    fun `the top menu can be called only while the disc allows it`() = withDisc("bdj-titles") { player ->
        player.discTopMenu.await("the first title allows it") { it }
        delay(1_500)
        player.sendDiscKey(DiscKey.Right)
        player.discTopMenu.await("the second title forbids it") { !it }
    }

    @Test
    fun `a disc without a top menu says so`() = withDisc("hdmv-logic") { player ->
        player.pictureShown.await("a picture") { it }
        delay(2_000)
        assertEquals(false, player.discTopMenu.value)
    }

    @Test
    fun `a still under a menu is not a stalled player`() = withDisc("hdmv-stills") { player ->
        player.discMenu.await("the menu") { it == DiscMenu.Showing }
        delay(FROZEN_DEAD_MS + 2_000)
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertEquals(false, player.isBuffering.value)
    }
}
