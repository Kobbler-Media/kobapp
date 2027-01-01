package dev.kobbler.app.ui.navigation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.ui.dashboard.ActivityTab
import dev.kobbler.app.ui.dashboard.WantedTab
import kotlin.test.Test
import kotlin.test.assertTrue

/** What [TabPageStubs] leaves out: every other page a remote can get to. */
internal val tvPageRoutes: Map<String, (HttpExchange) -> String> = TabPageStubs.routes + mapOf(
    "/api/v1/admin/discover/browse" to { _ ->
        """{"for_you":[],"rows":[${(1..3).joinToString(",") { s ->
            """{"title":"Row $s","section_key":"row_$s","sort_order":$s,"see_all":{"list":"popular","params":{}},"items":[${(1..12).joinToString(",") { """{"provider":"tmdb","provider_id":"$s$it","media_type":"movie","title":"Found $s.$it","year":2024}""" }}]}"""
        }}]}"""
    },
    "/api/v1/admin/discover/new/filters" to { _ -> """{"genres":["Action","Comedy","Drama","Horror"],"networks":[{"id":49,"name":"HBO"}],"studios":[{"id":3,"name":"Pixar"}],"services":[{"id":8,"name":"Netflix"}],"certificates":["PG","R"],"languages":[{"id":"en","name":"English"}]}""" },
    "/api/v1/admin/me" to { _ -> """{"user_id":"p1","email":"alex@home","role":"admin"}""" },
    "/api/v1/admin/discover/rows" to { _ -> """{"rows":[{"id":"popular-tv","title":"Popular TV","list":"popular","params":{"type":"tv"}},{"id":"c1","title":"Heists","list":"popular","params":{},"custom":true}]}""" },
    "/api/v1/admin/movies/genres" to { _ -> """{"genres":[{"name":"Action","count":3},{"name":"Comedy","count":2}]}""" },
    "/api/v1/admin/livetv/recordings" to { _ -> """{"items":[],"total":0}""" },
    "/api/v1/admin/sports/leagues" to { _ -> TabPageStubs.list(30, ""","total_count":30""") { """{"id":"s$it","title":"League $it"}""" } },
    "/api/v1/library/stats" to { _ -> """{"downloads_active":2}""" },
    "/api/v1/admin/jobs/running" to { _ -> """{"count":1}""" },
    "/api/v1/admin/notifications/inbox/unread-count" to { _ -> """{"count":3}""" },
)

internal class TvPage(val name: String, val ready: String, val top: String, val opensOn: String, val open: (NavigationState) -> Unit)

private fun tab(tab: Destination.Tab, ready: String, top: String, opensOn: String) = TvPage(tab.title, ready, top, opensOn) { it.navigate(tab) }

/** Every page outside a title's own, and the control it starts on. */
internal val tvPages = listOf(
    tab(Destination.Tab.Home, "Shelf 1", "Queued 1", "Queued 1"),
    tab(Destination.Tab.Discover, "Found 1.1", "Discover", "Action"),
    TvPage("Discover list", "Fresh 1", "New movies and shows", "Fresh 1") { it.openDiscoverList(TitleFilter()) },
    tab(Destination.Tab.Movies, "Film 1", "Movies", "Queued 1"),
    tab(Destination.Tab.TvShows, "Show 1", "TV shows", "Show 1"),
    tab(Destination.Tab.Sports, "League 1", "Sports", "League 1"),
    tab(Destination.Tab.Books, "Book 1", "Books", "Book 1"),
    tab(Destination.Tab.Audiobooks, "Book 1", "Audiobooks", "Book 1"),
    TvPage("Search", "Genre", "Genre", "field") { it.openSearch() },
    tab(Destination.Tab.Watchlist, "Listed 1", "Watchlist", "Queued 1"),
    tab(Destination.Tab.Calendar, "Release 1", "Calendar", "Release 1"),
    tab(Destination.Tab.Downloads, "Download 1", "Downloads", "Download 1"),
    TvPage("Wanted", "Want 1", "Wanted", "Want 1") { it.wantedTab.value = WantedTab.Wanted; it.navigate(Destination.Tab.Downloads) },
    TvPage("Activity", "Watched 1", "Activity", "Watched 1") { it.navigate(Destination.Tab.Activity); it.activityTab.value = ActivityTab.History },
    TvPage("Notifications", "Note 1", "Activity", "Note 1") { it.navigate(Destination.Tab.Activity); it.activityTab.value = ActivityTab.Notifications },
    tab(Destination.Tab.LiveTv, "Channel 1", "Live TV", "Programme 1"),
    tab(Destination.Tab.Iptv, "Iptv 1", "IPTV", "Iptv 1"),
    tab(Destination.Tab.Settings, "Settings", "Settings", "Active profile"),
    tab(Destination.Tab.More, "Notifications", "Notifications", "Notifications"),
    TvPage("Profile", "Profile", "Profile", "Display name") { it.navigate(Destination.Profile) },
    TvPage("Watch history", "Seen 1", "Watch history", "Seen 1") { it.navigate(Destination.WatchHistory) },
    TvPage("Menu", "Your menu", "Your menu", "Discover") { it.navigate(Destination.Menu) },
    TvPage("Home rows", "Heists", "Home rows", "Popular TV") { it.navigate(Destination.HomeRows) },
    TvPage("Series rules", "Rule 1", "Series", "Rule 1") { it.navigate(Destination.LiveSeriesRuleDetail(null)) },
)

/** Every page outside a title's own: where it starts, and what a remote can get to and away from. */
@OptIn(ExperimentalTestApi::class)
class TvPagesRemoteTest {

    private fun faults(page: TvPage): List<String> {
        val faults = mutableListOf<String>()
        onTv(tvPageRoutes) {
            open(page)
            val on = focused()
            if (on == null || page.opensOn !in on) faults += "opens on $on, not ${page.opensOn}"
            val top = ui.onAllNodes(hasText(page.top, substring = true)).fetchSemanticsNodes().filter { it.boundsInRoot.left >= 60f }.minOfOrNull { it.positionInRoot.y }
            if (top == null || top < 0f) faults += "${page.top} is at $top"
            val arrows = arrows()
            if (arrows.unreached.isNotEmpty()) faults += "no way to ${arrows.unreached}"
            if (arrows.stuck.isNotEmpty()) faults += "no way out of ${arrows.stuck}"
        }
        return faults
    }

    @Test
    fun `every page starts at its top on its main control, and the arrows get everywhere and back out`() {
        val found = tvPages.associate { page -> page.name to (runCatching { faults(page) }.getOrElse { listOf("${it::class.simpleName} ${it.message?.take(200)}") }) }.filterValues { it.isNotEmpty() }
        assertTrue(found.isEmpty(), found.entries.joinToString("\n") { (page, faults) -> "$page: $faults" })
    }
}
