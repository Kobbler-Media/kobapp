package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals

class MpvVideoCropTest {
    @Test
    fun cropsToThePartShownInThePicturesOwnPixels() {
        assertEquals("", mpvVideoCrop(WholePicture, 1920, 1080))
        assertEquals("1920x864+0+108", mpvVideoCrop(PictureCrop(0.0, 0.1, 1.0, 0.8), 1920, 1080))
        assertEquals("", mpvVideoCrop(PictureCrop(0.0, 0.1, 1.0, 0.8), 0, 0))
    }
}
