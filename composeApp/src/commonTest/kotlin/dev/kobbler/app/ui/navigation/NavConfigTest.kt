package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.withHidden
import dev.kobbler.app.ui.dashboard.SearchScope
import dev.kobbler.app.ui.navigation.Destination.Tab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavConfigTest {

    private val everything = defaultMenu(isKids = false)

    private fun menu(vararg ids: String) = ids.map { MenuEntry(it) }

    private fun config(menu: List<MenuEntry>, canWant: Boolean = true, offline: Boolean = true) =
        navConfigFor(menu, canWant, offline)

    @Test
    fun theBottomBarKeepsItsUsualFiveUntilAnOrderIsSet() {
        val cases = listOf(
            everything to listOf(Tab.Home, Tab.Movies, Tab.TvShows, Tab.Audiobooks, Tab.Calendar),
            everything.withHidden("audiobooks", true) to listOf(Tab.Home, Tab.Discover, Tab.Movies, Tab.TvShows, Tab.Calendar),
            menu("audiobooks", "books", "calendar") to listOf(Tab.Home, Tab.Audiobooks, Tab.Books, Tab.Calendar),
            menu("books", "iptv", "movies", "tv", "calendar") to listOf(Tab.Home, Tab.Books, Tab.Iptv, Tab.Movies, Tab.TvShows),
        )
        for ((menu, bar) in cases) assertEquals(bar, config(menu).bottomBarTabs)
    }

    @Test
    fun theMenuFollowsItsOrderAndLeavesOutWhatThisAppHasNoPageFor() {
        assertEquals(
            listOf(Tab.Home, Tab.Books, Tab.Watchlist, Tab.Movies),
            config(menu("books", "watchlist", "something-new", "movies")).menuTabs,
        )
    }

    @Test
    fun entriesThatWouldOnlyShowAnErrorAreLeftOut() {
        assertTrue(Tab.Downloads !in config(everything, canWant = false).menuTabs)
        assertTrue(Tab.Offline !in config(everything, offline = false).menuTabs)
        assertTrue(config(everything).menuTabs.containsAll(listOf(Tab.Downloads, Tab.Offline)))
    }

    @Test
    fun searchOffersOnlyTheSectionsInTheMenu() {
        assertEquals(SearchScope.entries.toList(), searchScopesFor(config(everything)))
        assertEquals(listOf(SearchScope.All, SearchScope.Books), searchScopesFor(config(menu("audiobooks"))))
        assertEquals(listOf(SearchScope.All, SearchScope.Movies, SearchScope.Iptv), searchScopesFor(config(menu("movies", "iptv"))))
    }

    @Test
    fun searchingEverythingAsksOnlyAboutWhatIsOffered() {
        fun asked(vararg ids: String) = SearchScope.All.discoverMediaTypes(searchScopesFor(config(menu(*ids))))
        assertEquals(setOf("movie", "tv"), SearchScope.All.discoverMediaTypes(searchScopesFor(config(everything))))
        assertEquals(setOf("movie"), asked("movies", "books"))
        assertEquals(setOf("book"), asked("books"))
        assertEquals(emptySet(), asked("livetv"))
    }

    @Test
    fun homeStandsInForATabThatLeavesTheMenu() {
        val noBooks = config(everything.withHidden("books", true))
        val nav = NavigationState().apply { navigate(Tab.Books) }
        nav.leaveMissingTab(noBooks)
        assertEquals<Destination>(Tab.Home, nav.current)

        nav.navigate(Tab.Books)
        nav.navigate(Destination.BookDetail("b1"))
        nav.leaveMissingTab(noBooks)
        assertEquals<Destination>(Destination.BookDetail("b1"), nav.current)
        nav.goBack()
        assertEquals<Destination>(Tab.Home, nav.current)

        for (tab in listOf(Tab.Movies, Tab.Settings)) {
            nav.navigate(tab)
            nav.leaveMissingTab(noBooks)
            assertEquals<Destination>(tab, nav.current)
        }
    }
}
