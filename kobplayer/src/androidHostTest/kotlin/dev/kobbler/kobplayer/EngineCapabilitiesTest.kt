package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What the server is told it may send follows the player that will open it.
class EngineCapabilitiesTest {

    @Test
    fun onlyVlcOpensDiscImagesItself() {
        assertEquals(listOf("bluray"), deviceDiscFormats(PlayerEngine.Vlc))
        assertEquals(emptyList(), deviceDiscFormats(PlayerEngine.Mpv))
    }

    @Test
    fun mpvDeinterlacesWhateverTheHardwareDecoderDoes() {
        assertTrue(deviceDecodesInterlaced(PlayerEngine.Mpv))
    }

    @Test
    fun androidOffersBothEngines() {
        assertEquals(listOf(PlayerEngine.Vlc, PlayerEngine.Mpv), playerEngines())
    }
}
