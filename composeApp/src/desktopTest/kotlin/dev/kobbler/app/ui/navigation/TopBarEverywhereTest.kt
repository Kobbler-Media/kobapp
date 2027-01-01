package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.platform.CastRouter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackProtocol
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.FakeBackend
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.LocalCastRouter
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** As on the web, no page of a desktop window is without search, and the ways to a TV and to full screen stay beside it. */
@OptIn(ExperimentalTestApi::class)
class TopBarEverywhereTest {

    private val pages: Map<String, (NavigationState) -> Unit> =
        (defaultNavConfig.menuTabs + Destination.Tab.Settings).associate { tab -> tab.title to { nav: NavigationState -> nav.navigate(tab) } } +
            listOf(
                Destination.MovieDetail("m1"), Destination.TvShowDetail("s1"), Destination.EpisodeDetail("e1"), Destination.BookDetail("b1"),
                Destination.AuthorDetail("a1"), Destination.SeriesDetail("s1"), Destination.DiscoverItemDetail("movie", "tmdb", "1"),
                Destination.PersonDetail("p1"), Destination.DiscoverPerson("1"), Destination.IptvChannelDetail("i1"), Destination.LiveChannelDetail("c1"),
                Destination.LiveRecordingDetail("r1"), Destination.LiveSeriesRuleDetail(null), Destination.Profile, Destination.WatchHistory,
                Destination.Menu, Destination.HomeRows,
            ).associate { page -> page.toString() to { nav: NavigationState -> nav.navigate(page) } } +
            ("a Discover list" to { nav: NavigationState -> nav.openDiscoverList(TitleFilter()) })

    @Test
    fun `every desktop page has the whole bar, clear of its way back`() = runUiTest(width = 1280, height = 800) {
        DataCache.clear()
        StubServer(tvPageRoutes).use { stub ->
            val nav = NavigationState()
            var toggled = 0
            val router = CastRouter(listOf(FakeBackend(PlaybackProtocol.GoogleCast).apply { found("Projector TV") }))
            setContent {
                val auth = AuthState(rememberCoroutineScope(), FormFactor.Desktop)
                CompositionLocalProvider(LocalAuthState provides auth, LocalCastRouter provides router) {
                    KobappTheme(formFactor = FormFactor.Desktop) {
                        val api = KobblerApi(HttpClient(), stub.url, "token", canWant = true, isAdmin = true)
                        DesktopScaffold(nav, defaultNavConfig, api, FormFactor.Desktop, null, GlobalPlayerState(), onToggleFullscreen = { toggled++ })
                    }
                }
            }
            mainClock.advanceTimeBy(1_000)
            for ((name, open) in pages) {
                runOnIdle { open(nav) }
                mainClock.advanceTimeBy(500)
                waitForIdle()
                for (control in listOf("Play on", "Fullscreen", "Account")) {
                    assertEquals(1, onAllNodesWithContentDescription(control).fetchSemanticsNodes().size, "$name: $control")
                }
                val search = onNodeWithText("Search kobbler").getUnclippedBoundsInRoot()
                assertTrue(search.top < 20.dp && search.right - search.left > 300.dp, "$name: search at $search")
                if (onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isNotEmpty()) {
                    val back = onAllNodesWithContentDescription("Back").onFirst().getUnclippedBoundsInRoot()
                    assertTrue(back.right <= search.left || back.top >= search.bottom, "$name: Back at $back is under search at $search")
                }
                val before = toggled
                onNodeWithContentDescription("Fullscreen").performClick()
                assertEquals(before + 1, toggled, name)
            }
            onNodeWithText("Search kobbler").performClick()
            waitUntil("search opens from a page of its own", UiTimeoutMs) { onAllNodesWithText("Search kobbler").fetchSemanticsNodes().isEmpty() }
        }
    }
}
