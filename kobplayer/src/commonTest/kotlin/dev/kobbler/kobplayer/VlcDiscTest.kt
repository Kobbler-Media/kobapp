package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VlcDiscTest {

    @Test
    fun aBlurayImageOpensAtTheNamedPlaylistWithoutMenus() {
        val options = vlcMediaOptions(MediaSource.Url("https://x/direct", discPlaylist = 800), PlayerConfig())

        assertTrue("no-bluray-menu" in options, "$options")
        assertTrue("bluray-playlist=800" in options, "$options")
        assertEquals(emptyList(), options.filter { it.startsWith("demux=") })
    }

    @Test
    fun aFileIsNoDisc() {
        val options = vlcMediaOptions(MediaSource.Url("https://x/y.mkv"), PlayerConfig())

        assertTrue(options.none { it.startsWith("bluray-") || it == "no-bluray-menu" }, "$options")
    }
}
