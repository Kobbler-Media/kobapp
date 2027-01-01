package dev.kobbler.app.ui.navigation

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Whatever a remote opens takes focus, and Back gives it to what was pressed. */
@OptIn(ExperimentalTestApi::class)
class TvFocusReturnTest {

    private class Opener(val page: String, val control: String, val hold: Boolean = false)

    private val openers = listOf(
        Opener("Home", "Queued 1 Queued 1", hold = true),
        Opener("Home", "See all"),
        Opener("Home", "Details"),
        Opener("Home", "Pick 1.1 2024"),
        Opener("Discover", "All genres"),
        Opener("Discover", "More filters"),
        Opener("Discover", "Search Discover"),
        Opener("Discover", "Found 1.1 2024"),
        Opener("Discover list", "Filters"),
        Opener("Discover list", "Add to Home"),
        Opener("Discover list", "Fresh 1"),
        Opener("Movies", "Categories"),
        Opener("Movies", "A to Z"),
        Opener("Movies", "Find by name"),
        Opener("Movies", "Search Movies"),
        Opener("Movies", "Film 1 2020"),
        Opener("TV shows", "Search TV shows"),
        Opener("Books", "Book 1", hold = true),
        Opener("Books", "Search Books"),
        Opener("Watchlist", "Search Watchlist"),
        Opener("Search", "Genre"),
        Opener("Live TV", "Another time Pick a time"),
        Opener("IPTV", "Search IPTV"),
        Opener("Notifications", "Clear read"),
        Opener("Settings", "Home rows What everyone's Home suggests"),
        Opener("Settings", "Default audio language Auto"),
        Opener("More", "Sign out"),
    )

    @Test
    fun `what opens takes focus, and Back returns it to what was pressed`() {
        val faults = openers.mapNotNull { opener -> runCatching { check(opener) }.exceptionOrNull()?.let { "${opener.page}, ${opener.control}: ${it.message}" } }
        assertTrue(faults.isEmpty(), faults.joinToString("\n"))
    }

    private fun check(opener: Opener) = onTv(tvPageRoutes) {
        open(tvPages.first { it.name == opener.page })
        assertTrue(goTo(opener.control), "not found; on ${focused()}")
        val page = nav.current
        if (opener.hold) hold() else press(Key.Enter)
        settle(1_000)
        assertTrue(layers() > 1 || nav.current != page || nav.searchOpen, "opened nothing")
        assertTrue(focused() != null, "what opened has no focus")
        press(Key.Escape)
        settle(1_500)
        assertEquals(1, layers(), "still open")
        assertEquals(page, nav.current)
        assertEquals(opener.control, focused())
    }

    @Test
    fun `a page that failed starts on Retry, and on its own first control once it loads`() {
        val down = AtomicBoolean(true)
        val routes = tvPageRoutes + ("/api/v1/admin/tv/shows" to { ex -> if (down.get()) "broken" else tvPageRoutes.getValue("/api/v1/admin/tv/shows")(ex) })
        onTv(routes) {
            ui.runOnUiThread { nav.navigate(Destination.Tab.TvShows) }
            ui.waitUntil("the error", UiTimeoutMs) { settle(100); shows("Retry") }
            settle(1_000)
            assertEquals("Retry", focused())
            down.set(false)
            press(Key.Enter)
            ui.waitUntil("the shows", UiTimeoutMs) { settle(100); shows("Show 1") }
            settle(1_000)
            assertEquals("Show 1", focused())
        }
    }

    @Test
    fun `a page with nothing to focus still leads to the menu and back`() = onTv(tvPageRoutes + ("/api/v1/admin/watchlist" to { _ -> "[]" })) {
        ui.runOnUiThread { nav.navigate(Destination.Tab.Offline) }
        settle(2_000)
        press(Key.DirectionLeft)
        press(Key.DirectionUp)
        settle(1_000)
        assertTrue(nav.current != Destination.Tab.Offline, "the menu did not take the arrows")
    }
}
