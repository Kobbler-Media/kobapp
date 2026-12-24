package dev.kobbler.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuTest {

    private fun menu(vararg ids: String) = ids.map { MenuEntry(it) }

    private fun List<MenuEntry>.ids() = map { it.id }

    @Test
    fun movingWhatIsShownLeavesTheRestWhereItIs() {
        val before = menu("movies", "watchlist", "tv", "books")
        assertEquals(listOf("books", "watchlist", "movies", "tv"), before.reordered(listOf("books", "movies", "tv")).ids())
    }

    @Test
    fun leavingSectionsOutIsNotReordering() {
        assertTrue(defaultMenu(isKids = false).inDefaultOrder)
        assertTrue(defaultMenu(isKids = true).inDefaultOrder)
        assertTrue(menu("movies", "books", "calendar").inDefaultOrder)
        assertFalse(menu("books", "movies").inDefaultOrder)
    }

    @Test
    fun hiddenIsOfferedButNotShown() {
        val menu = defaultMenu(isKids = false).withHidden("books", true)
        assertTrue(menu.offers("books"))
        assertFalse(menu.shows("books"))
        assertTrue(menu.shows("books", "audiobooks"))
    }
}
