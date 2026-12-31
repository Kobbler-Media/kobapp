package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.inDefaultOrder
import dev.kobbler.app.offline.Offline
import dev.kobbler.app.ui.dashboard.SearchScope

/** [menuTabs] is the drawer, sidebar and rail. Settings is not in it; the scaffolds add their own way in. */
data class NavConfig(
    val bottomBarTabs: List<Destination.Tab>,
    val menuTabs: List<Destination.Tab>,
)

private const val BottomBarSize = 5

private val UsualBottomTabs = setOf(
    Destination.Tab.Home,
    Destination.Tab.Movies,
    Destination.Tab.TvShows,
    Destination.Tab.Audiobooks,
    Destination.Tab.Calendar,
)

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

fun navConfigFor(menu: List<MenuEntry>, canWant: Boolean = true, offline: Boolean = Offline.engine != null): NavConfig {
    val tabs = listOf(Destination.Tab.Home) + menuPages(menu, canWant, offline).filterNot { it.first.hidden }.map { it.second }
    val bottom = if (menu.inDefaultOrder) {
        val usual = tabs.filter { it in UsualBottomTabs }
        val picked = usual + (tabs - usual.toSet()).take(BottomBarSize - usual.size)
        tabs.filter { it in picked }
    } else {
        tabs.take(BottomBarSize)
    }
    return NavConfig(bottomBarTabs = bottom, menuTabs = tabs)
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
