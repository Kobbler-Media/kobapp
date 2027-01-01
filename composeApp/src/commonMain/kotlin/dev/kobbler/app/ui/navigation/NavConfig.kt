package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.inDefaultOrder
import dev.kobbler.app.offline.Offline
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.dashboard.SearchScope

/**
 * [menuTabs] is the sidebar and rail; a phone spreads them over its bottom bar, Library and More.
 * Settings is not in it; the scaffolds add their own way in.
 */
data class NavConfig(
    val bottomBarTabs: List<Destination.Tab>,
    val menuTabs: List<Destination.Tab>,
    val libraryTabs: List<Destination.Tab>,
) {
    val moreTabs: List<Destination.Tab> = menuTabs - bottomBarTabs.toSet() - libraryTabs.toSet()

    /** As on the web, what the account leads to is out of the sidebar. A remote has no corner to reach for, so a TV ends its own with the account. */
    fun sidebarTabs(formFactor: FormFactor): List<Destination.Tab> =
        if (formFactor == FormFactor.TV) menuTabs - moreTabs.toSet() + Destination.Tab.More else menuTabs - ManagedTabs
}

/** What needs managing, which the account leads to. */
internal val ManagedTabs = setOf(Destination.Tab.Downloads, Destination.Tab.Activity)

private val UsualLibrary = listOf(
    Destination.Tab.Movies,
    Destination.Tab.TvShows,
    Destination.Tab.LiveTv,
    Destination.Tab.Iptv,
    Destination.Tab.Sports,
    Destination.Tab.Audiobooks,
    Destination.Tab.Books,
)

/** The bottom bar's entry a tab is reached from, or the tab itself when it has its own. */
internal fun NavConfig.barTabFor(tab: Destination.Tab): Destination.Tab = when (tab) {
    in bottomBarTabs -> tab
    in libraryTabs -> Destination.Tab.Library
    else -> Destination.Tab.More
}

/** Null for an entry only the web has a page for. */
private fun tabForEntry(id: String): Destination.Tab? = when (id) {
    "discover" -> Destination.Tab.Discover
    "movies" -> Destination.Tab.Movies
    "tv" -> Destination.Tab.TvShows
    "sports" -> Destination.Tab.Sports
    "livetv" -> Destination.Tab.LiveTv
    "iptv" -> Destination.Tab.Iptv
    "audiobooks" -> Destination.Tab.Audiobooks
    "books" -> Destination.Tab.Books
    "watchlist" -> Destination.Tab.Watchlist
    "offline" -> Destination.Tab.Offline
    "downloads" -> Destination.Tab.Downloads
    "calendar" -> Destination.Tab.Calendar
    "activity" -> Destination.Tab.Activity
    else -> null
}

/** The entries this device and person have a page for. Downloads are contributor-only on the server. */
internal fun menuPages(
    menu: List<MenuEntry>,
    canWant: Boolean,
    offline: Boolean = Offline.engine != null,
): List<Pair<MenuEntry, Destination.Tab>> = menu.mapNotNull { entry ->
    val tab = tabForEntry(entry.id) ?: return@mapNotNull null
    when (tab) {
        Destination.Tab.Offline if !offline -> null
        Destination.Tab.Downloads if !canWant -> null
        else -> entry to tab
    }
}

fun navConfigFor(
    menu: List<MenuEntry>,
    canWant: Boolean = true,
    offline: Boolean = Offline.engine != null,
    isKids: Boolean = false,
): NavConfig {
    val tabs = listOf(Destination.Tab.Home) + menuPages(menu, canWant, offline).filterNot { it.first.hidden }.map { it.second }
    val library = if (menu.inDefaultOrder) UsualLibrary.filter { it in tabs } else tabs.filter { it in UsualLibrary }
    val second = when {
        Destination.Tab.Discover in tabs -> Destination.Tab.Discover
        isKids -> null
        else -> library.find { it == Destination.Tab.LiveTv } ?: library.find { it == Destination.Tab.Iptv } ?: library.firstOrNull()
    }
    return NavConfig(
        bottomBarTabs = listOfNotNull(Destination.Tab.Home, second, Destination.Tab.Library, Destination.Tab.More),
        menuTabs = tabs,
        libraryTabs = library,
    )
}

val defaultNavConfig = navConfigFor(defaultMenu(isKids = false))

fun searchScopesFor(config: NavConfig): List<SearchScope> {
    val tabs = config.menuTabs
    return SearchScope.entries.filter {
        when (it) {
            SearchScope.All -> true
            SearchScope.Movies -> Destination.Tab.Movies in tabs
            SearchScope.Tv -> Destination.Tab.TvShows in tabs
            SearchScope.Sports -> Destination.Tab.Sports in tabs
            SearchScope.Books -> Destination.Tab.Books in tabs || Destination.Tab.Audiobooks in tabs
            SearchScope.LiveTv -> Destination.Tab.LiveTv in tabs
            SearchScope.Iptv -> Destination.Tab.Iptv in tabs
        }
    }
}
