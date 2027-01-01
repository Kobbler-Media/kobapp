package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.withHidden
import dev.kobbler.app.platform.FormFactor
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
    fun withoutDiscoverItsPlaceGoesToLiveTelevisionOrTheFirstSection() {
        val cases = listOf(
            everything to Tab.Discover,
            menu("books", "movies", "discover") to Tab.Discover,
            everything.withHidden("discover", true) to Tab.LiveTv,
            menu("movies", "iptv") to Tab.Iptv,
            menu("calendar", "books", "movies") to Tab.Books,
            menu("calendar") to null,
        )
        for ((menu, second) in cases) {
            assertEquals(listOfNotNull(Tab.Home, second, Tab.Library, Tab.More), config(menu).bottomBarTabs)
        }
        assertEquals(
            listOf(Tab.Home, Tab.Library, Tab.More),
            navConfigFor(defaultMenu(isKids = true), isKids = true).bottomBarTabs,
        )
    }

    @Test
    fun aPhoneReachesTheWholeMenuFromItsBarLibraryAndMore() {
        for (menu in listOf(everything, everything.withHidden("discover", true), menu("books", "watchlist", "movies", "activity"))) {
            val config = config(menu)
            assertEquals(config.menuTabs.toSet(), (config.bottomBarTabs + config.libraryTabs + config.moreTabs).toSet() - setOf(Tab.Library, Tab.More))
        }
    }

    @Test
    fun aTvReachesTheWholeMenuFromItsSidebarAndTheAccount() {
        for (menu in listOf(everything, everything.withHidden("discover", true), menu("books", "watchlist", "movies", "activity"))) {
            val config = config(menu)
            val sidebar = config.sidebarTabs(FormFactor.TV)
            assertEquals(Tab.More, sidebar.last())
            assertEquals(config.menuTabs.toSet(), (sidebar + config.moreTabs).toSet() - Tab.More)
            assertTrue(sidebar.none { it in config.moreTabs })
        }
        val leftOut = listOf(Tab.Watchlist, Tab.Downloads, Tab.Offline, Tab.Calendar, Tab.Activity)
        assertEquals(leftOut.toSet(), config(everything).moreTabs.toSet())
    }

    @Test
    fun theLibraryFollowsAMenuOrderAndOtherwiseKeepsLiveTelevisionNearTheTop() {
        assertEquals(
            listOf(Tab.Movies, Tab.TvShows, Tab.LiveTv, Tab.Iptv, Tab.Sports, Tab.Audiobooks, Tab.Books),
            config(everything).libraryTabs,
        )
        assertEquals(listOf(Tab.Books, Tab.LiveTv, Tab.Movies), config(menu("books", "livetv", "calendar", "movies")).libraryTabs)
    }

    @Test
    fun thePageAPhoneTabIsReachedFromIsLit() {
        val config = config(everything)
        val cases = listOf(
            Tab.Home to Tab.Home, Tab.Discover to Tab.Discover, Tab.Movies to Tab.Library, Tab.LiveTv to Tab.Library,
            Tab.Library to Tab.Library, Tab.Watchlist to Tab.More, Tab.Settings to Tab.More,
        )
        for ((tab, lit) in cases) assertEquals(lit, config.barTabFor(tab))
        assertEquals(Tab.LiveTv, config(everything.withHidden("discover", true)).barTabFor(Tab.LiveTv))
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
