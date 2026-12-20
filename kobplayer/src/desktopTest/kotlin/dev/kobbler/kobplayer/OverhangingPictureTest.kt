package dev.kobbler.kobplayer

import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertNotNull

/** A picture larger than the screen, cropped to fill it or with its bars trimmed, and one resumed mid-line. */
class OverhangingPictureTest {

    private val clip = resourceUrl("red_band_176x100_subtitled.mkv")

    // The red band is the middle half of the picture: cut to its middle 60%, it fills 83% of the window.
    private suspend fun cutsThePictureAndKeepsItsSubtitles(player: Player, sink: () -> DesktopVideo) {
        sink().reportSize(704, 240, PictureCrop(0.0, 0.2, 1.0, 0.6))
        player.load(MediaSource.Url(clip, subtitleOrdinal = 0, startTimeSec = 4))
        assertNotNull(
            awaitFrame(sink()) { it.width == 704 && it.height == 240 && it.showsText() && it.isRed(10, 36) && it.isBlue(10, 5) },
            "no subtitle over the picture cut to the window",
        )
    }

    private suspend fun showsTheLineOnScreenWhereItResumes(player: Player, sink: () -> DesktopVideo) {
        sink().reportSize(704, 400)
        player.load(MediaSource.Url(clip, subtitleOrdinal = 0, startTimeSec = 6))
        assertNotNull(awaitFrame(sink()) { it.showsText() }, "no subtitle after resuming")
    }

    private suspend fun showsTheLineOnScreenWhereItSeeks(player: Player, sink: () -> DesktopVideo) {
        sink().reportSize(704, 400)
        player.load(MediaSource.Url(clip, subtitleOrdinal = 0))
        player.currentMs.await("under way") { it > 200 }
        player.seekTo(6_000)
        assertNotNull(awaitFrame(sink()) { it.showsText() }, "no subtitle after seeking")
    }

    private fun Bitmap.showsText() = (0 until width step 2).any { x -> (0 until height step 2).any { y -> isBright(x, y) } }

    @Test
    fun vlcCutsThePicture() = withPlayer { cutsThePictureAndKeepsItsSubtitles(it) { it.video!! } }

    @Test
    fun mpvCutsThePicture() = withMpvPlayer { cutsThePictureAndKeepsItsSubtitles(it) { it.video!! } }

    @Test
    fun vlcResumesMidLine() = withPlayer { showsTheLineOnScreenWhereItResumes(it) { it.video!! } }

    @Test
    fun mpvResumesMidLine() = withMpvPlayer { showsTheLineOnScreenWhereItResumes(it) { it.video!! } }

    @Test
    fun vlcSeeksMidLine() = withPlayer { showsTheLineOnScreenWhereItSeeks(it) { it.video!! } }

    @Test
    fun mpvSeeksMidLine() = withMpvPlayer { showsTheLineOnScreenWhereItSeeks(it) { it.video!! } }
}
