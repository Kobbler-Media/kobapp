package dev.kobbler.app.ui.navigation

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.ui.dashboard.ActivityTab
import dev.kobbler.app.ui.dashboard.WantedTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a TV's menu leaves out is behind the avatar at its foot, on a page shaped like the web's /more. */
@OptIn(ExperimentalTestApi::class)
class TvAccountPageTest {

    private fun onAccount(test: TvRemote.() -> Unit) = onTv(tvPageRoutes) {
        press(Key.Escape)
        repeat(20) { press(Key.DirectionDown) }
        assertEquals(Destination.Tab.More, nav.current, "stepping down to the avatar shows its page")
        ui.waitUntil("the counts", UiTimeoutMs) { settle(100); shows("1 running") && shows("2 active") && shows("3 unread") }
        press(Key.Enter)
        test()
    }

    @Test
    fun `everything the menu leaves out opens from there, and Back returns to it`() = onAccount {
        assertTrue("Notifications" in focused().orEmpty(), "opens on ${focused()}")
        val rows = listOf(
            "Notifications" to Destination.Tab.Activity,
            "Watchlist" to Destination.Tab.Watchlist,
            "Offline" to Destination.Tab.Offline,
            "Calendar" to Destination.Tab.Calendar,
            "Downloads" to Destination.Tab.Downloads,
            "Wanted" to Destination.Tab.Downloads,
            "Activity" to Destination.Tab.Activity,
            "Settings" to Destination.Tab.Settings,
            "Your profile" to Destination.Profile,
        )
        for ((row, page) in rows) {
            if (row != "Notifications") press(Key.DirectionDown)
            assertTrue(focused().orEmpty().startsWith(row), "$row comes next, not ${focused()}")
            press(Key.Enter)
            assertEquals(page, nav.current, row)
            when (row) {
                "Notifications" -> assertEquals(ActivityTab.Notifications, nav.activityTab.value)
                "Activity" -> assertEquals(ActivityTab.History, nav.activityTab.value)
                "Downloads" -> assertEquals(WantedTab.Downloads, nav.wantedTab.value)
                "Wanted" -> assertEquals(WantedTab.Wanted, nav.wantedTab.value)
            }
            press(Key.Escape)
            settle(1_000)
            assertEquals(Destination.Tab.More, nav.current, "Back from $row")
            assertTrue(focused().orEmpty().startsWith(row), "Back from $row lands on ${focused()}")
        }
        press(Key.DirectionDown)
        press(Key.Enter)
        assertTrue(shows("Sign out?"))
        press(Key.Escape)
        assertEquals("Sign out", focused())
    }

    @Test
    fun `the menu steps back into a page opened from there, and Enter on the avatar goes to its top`() = onAccount {
        press(Key.DirectionDown)
        press(Key.Enter)
        assertEquals(Destination.Tab.Watchlist, nav.current)
        ui.waitUntil("the list", UiTimeoutMs) { settle(100); shows("Listed 1") }
        repeat(2) { press(Key.DirectionLeft) }
        settle(1_000)
        assertEquals(null, focused(), "on the menu")
        assertEquals(Destination.Tab.Watchlist, nav.current)
        press(Key.DirectionRight)
        assertEquals(Destination.Tab.Watchlist, nav.current)
        repeat(2) { press(Key.DirectionLeft) }
        press(Key.Enter)
        assertEquals(Destination.Tab.More, nav.current)
    }
}
