package dev.kobbler.kobplayer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscPlaybackTest {

    private val lengthMs = MutableStateFlow(0L)
    private val disc = DiscPlayback(lengthMs)
    private val menus = MediaSource.Url("http://h/disc.iso", disc = DiscStart.Menus)

    @Test
    fun onlyADiscWithItsMenusHasAMenu() {
        listOf(null, MediaSource.Url("http://h/film.mkv"), menus.copy(disc = DiscStart.Title(1))).forEach { source ->
            disc.load(source)
            disc.showMenu(true)
            assertEquals(DiscMenu.None, disc.menu.value, "$source")
            assertEquals(false, disc.idles, "$source")
            assertEquals(5_000L, disc.position(5_000), "$source")
            assertEquals(5_000L, disc.startMs(5_000), "$source")
        }
        disc.load(menus)
        assertEquals(DiscMenu.Hidden, disc.menu.value)
        disc.showMenu(true)
        assertEquals(DiscMenu.Showing, disc.menu.value)
        disc.load(menus)
        assertEquals(DiscMenu.Hidden, disc.menu.value, "a menu outlived its disc")
    }

    @Test
    fun onlyADiscWithItsMenusHasATopMenu() {
        disc.load(MediaSource.Url("http://h/film.mkv"))
        disc.allowTopMenu(true)
        assertEquals(false, disc.topMenu.value)
        disc.load(menus)
        assertEquals(false, disc.topMenu.value)
        disc.allowTopMenu(true)
        assertEquals(true, disc.topMenu.value)
        disc.load(menus)
        assertEquals(false, disc.topMenu.value, "a permission outlived its disc")
    }

    @Test
    fun aDiscIdlesUnderAMenuAndWithoutALength() {
        disc.load(menus)
        assertEquals(true, disc.idles)
        assertNull(disc.position(5_000))
        lengthMs.value = 60_000
        assertEquals(false, disc.idles)
        assertEquals(5_000L, disc.position(5_000))
        assertNull(disc.startMs(5_000))
        disc.showMenu(true)
        assertEquals(true, disc.idles)
    }

    @Test
    fun stillsAndLoopsAreNoFaults() {
        fun glitch(kind: PlaybackGlitch.Kind) = PlaybackGlitch(kind, 0, "", emptyList())
        disc.load(menus)
        PlaybackGlitch.Kind.entries.forEach { assertEquals(it == PlaybackGlitch.Kind.PlayIgnored, disc.isFault(glitch(it)), "$it") }
        disc.load(null)
        PlaybackGlitch.Kind.entries.forEach { assertEquals(true, disc.isFault(glitch(it)), "$it") }
    }
}
