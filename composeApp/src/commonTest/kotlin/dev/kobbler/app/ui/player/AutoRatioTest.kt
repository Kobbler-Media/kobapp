package dev.kobbler.app.ui.player

import dev.kobbler.kobplayer.AspectRatio
import kotlin.test.Test
import kotlin.test.assertEquals

class AutoRatioTest {
    @Test
    fun aPictureFillsOnlyAScreenOfNearlyItsShape() {
        for ((picture, wanted) in listOf(
            (1920 to 1080) to AspectRatio.CROP,
            (1920 to 1036) to AspectRatio.CROP,
            (1920 to 800) to AspectRatio.FIT,
            (720 to 576) to AspectRatio.FIT,
            (0 to 0) to AspectRatio.FIT,
        )) assertEquals(wanted, autoRatio(picture.first, picture.second, 1920, 1080), "$picture")
    }
}
