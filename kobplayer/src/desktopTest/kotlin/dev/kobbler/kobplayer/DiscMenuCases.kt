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

    /** Lays the picture out in a window as VideoSurface does and points at a place of the disc's 1920 by 1080. */
    private fun DesktopVideoPlayer.pointIn(width: Int, height: Int, x: Int, y: Int, press: Boolean = false) {
        val (videoWidth, videoHeight) = videoSize.value
        val frame = videoFrameRect(shownShape, videoWidth, videoHeight, width, height)
        val window = frame.windowIn(width, height)
        video!!.reportSize(window.width, window.height, frame.part(window))
        // Menus are drawn for a 16:9 picture, also where the disc shows none.
        val scale = minOf(width / 1920f, height / 1080f)
        pointDiscAt((width - 1920 * scale) / 2 + x * scale, (height - 1080 * scale) / 2 + y * scale, width, height, null, press)
    }

    @Test
    fun `a finger points at what is under it on a phone in every shape of the picture`() = withDisc("hdmv-pages") { player ->
        player.awaitYellow("PLAY", 240, 400)
        for (shape in listOf(AspectRatio.CROP, AspectRatio.STRETCH, AspectRatio.FIT, AspectRatio.CROP)) {
            player.setAspectRatio(shape)
            for ((row, x, y) in listOf(Triple(600, 235, 640), Triple(500, 560, 490), Triple(400, 560, 440))) {
                player.pointIn(3120, 1440, x, y)
                player.awaitYellow("$shape, $x,$y", 240, row)
            }
        }
    }

    @Test
    fun `a finger hits what is under it on a disc without video`() = withDisc("bdj-awt") { player ->
        player.awaitYellow("the first cell", 300, 190)
        for ((x, y) in listOf(700 to 190, 300 to 190, 500 to 190)) {
            player.pointIn(3120, 1440, x, y, press = true)
            assertNotNull(awaitFrame(player.video!!) { it.width.toLong() * 9 / 16 - it.height in -2..2 && it.isYellow(x, y) }, "$x,$y of ${player.videoSize.value} is not lit")
        }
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
    fun `the top menu opens from a paused film`() = withDisc("hdmv-pages") { player ->
        player.awaitYellow("PLAY", 240, 400)
        player.sendDiscKey(DiscKey.Select)
        player.discMenu.await("the film") { it == DiscMenu.Hidden }
        player.currentMs.await("the film under way") { it > 500 }
        player.pause()
        player.awaitState(PlayerState.PAUSED, "the player's pause")
        player.sendDiscKey(DiscKey.TopMenu)
        player.discMenu.await("the top menu") { it == DiscMenu.Showing }
        player.awaitYellow("PLAY of the top menu", 240, 400)
        player.awaitState(PlayerState.PLAYING, "going to the menu")
    }

    private suspend fun DesktopVideoPlayer.openPopup(firstItemY: Int) {
        currentMs.await("the film under way") { it > 500 }
        sendDiscKey(DiscKey.PopupMenu)
        delay(500)
        repeat(3) { sendDiscKey(DiscKey.Left) }
        awaitYellow("the pop-up", 150, firstItemY)
    }

    private suspend fun DesktopVideoPlayer.awaitState(wanted: PlayerState, after: String) {
        state.await("$wanted after $after") { it == wanted }
        delay(500)
        assertEquals(wanted, state.value, "$after, half a second on")
        assertEquals(wanted == PlayerState.PAUSED && "PAUSE" in after, discPaused.value, "$after: the disc's own pause")
    }

    @Test
    fun `the disc's pause is the player's, and either resumes what the other paused`() = withDisc("bdj-transport") { player ->
        player.openPopup(115)
        fun select() = player.sendDiscKey(DiscKey.Select)
        select()
        player.awaitState(PlayerState.PAUSED, "the menu's PAUSE")
        select()
        player.awaitState(PlayerState.PLAYING, "its RESUME")
        select()
        player.awaitState(PlayerState.PAUSED, "a second PAUSE")
        player.play()
        player.awaitState(PlayerState.PLAYING, "the player's play")
        player.pause()
        player.awaitState(PlayerState.PAUSED, "the player's pause")
        select()
        player.awaitState(PlayerState.PLAYING, "RESUME of what the player paused")
        select()
        player.awaitState(PlayerState.PAUSED, "a third PAUSE")
        for (x in listOf(570, 990, 1410)) {
            player.sendDiscKey(DiscKey.Right)
            player.awaitYellow("the next item over the paused film", x, 115)
        }
        select()
        player.durationMs.await("the short clip") { it in 2_900..3_100 }
        player.awaitState(PlayerState.PLAYING, "leaving the paused film")
    }

    // Each second's line, where the film is blue.
    private fun Bitmap.isSubtitled() = (900..972 step 4).sumOf { y -> (960..1088 step 4).count { x -> isBright(x * width / 1920, y * height / 1080) } } > 40

    @Test
    fun `the menu picks the subtitles and the sound`() = listOf("bdj-transport" to 115, "hdmv-popup" to 950).forEach { (disc, firstItemY) ->
        withDisc(disc) { player ->
            suspend fun pick(item: Int) {
                player.openPopup(firstItemY)
                repeat(item) {
                    player.sendDiscKey(DiscKey.Right)
                    delay(300)
                }
                player.sendDiscKey(DiscKey.Select)
            }
            player.audioTracks.await("both sound tracks") { it.size == 2 }
            assertEquals(null, player.selectedSubtitleTrack.value)
            pick(1)
            player.selectedSubtitleTrack.await("$disc's subtitles") { it != null }
            assertNotNull(awaitFrame(player.video!!) { it.isSubtitled() }, "$disc: no subtitles in the picture")
            pick(2)
            player.selectedAudioTrack.await("$disc's second sound track") { it == player.audioTracks.value[1] }
        }
    }

    @Test
    fun `the top menu can be called only while the disc allows it`() = withDisc("bdj-titles") { player ->
        player.discTopMenu.await("the first title allows it") { it }
        delay(1_500)
        player.sendDiscKey(DiscKey.Right)
        player.discTopMenu.await("the second title forbids it") { !it }
    }

    /** The digit bdj-titles writes after TITLE, of 5 by 7 dots. */
    private fun Bitmap.titleNumber(): Int? {
        fun lit(column: Int, row: Int, x: Int = 320, y: Int = 306) =
            getColor((x + 5 * column + 2) * width / 1920, (y + 5 * row + 2) * height / 1080).let { it and 0xff > 150 && it shr 8 and 0xff > 150 }
        return when {
            !lit(2, 0) -> null
            lit(0, 3) -> 0
            lit(1, 3) -> 3
            lit(1, 0) -> 2
            else -> 1
        }
    }

    private fun DesktopVideoPlayer.awaitTitle(number: Int) =
        assertNotNull(awaitFrame(video!!) { it.titleNumber() == number }, "title $number is not drawn")

    @Test
    fun `a disc without video draws every title it goes to`() = withDisc("bdj-titles", 1920, 1080) { player ->
        player.awaitTitle(1)
        player.discTopMenu.await("the first title allows the top menu") { it }
        delay(1_500)
        for ((key, title) in listOf(DiscKey.TopMenu to 0, DiscKey.Right to 1, DiscKey.Right to 2, DiscKey.Right to 3, DiscKey.TopMenu to 0)) {
            player.sendDiscKey(key)
            player.awaitTitle(title)
            delay(1_500)
        }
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
