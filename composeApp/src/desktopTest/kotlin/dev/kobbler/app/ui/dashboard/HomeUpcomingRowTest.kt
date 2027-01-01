package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.localToday
import dev.kobbler.app.data.withHidden
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappDimens
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalKobappDimens
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.home.comingLabel
import dev.kobbler.app.ui.navigation.wideDimens
import dev.kobbler.app.ui.player.StubServer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@OptIn(ExperimentalTestApi::class)
class HomeUpcomingRowTest {

    private val discover =
        """{"watch_next":[{"media_type":"movie","media_id":"m1","title":"Queued 1","link":"/movies/m1","progress_percent":40}],""" +
            """"recently_added":[{"item_type":"movie","id":"r1","title":"Recent 1","subtitle":"2024","link":"/movies/r1"}],"sections":[]}"""

    private val upcoming = localToday().plus(1, DateTimeUnit.DAY).let { day ->
        """{"items":[{"media_type":"tv","id":"e1","show_id":"s1","title":"Next Show","subtitle":"S02E01 - Return",""" +
            """"date":"$day","link":"/tv/episodes/e1","reason":"watching"}]}"""
    }

    private class Opened {
        var item: UpcomingItem? = null
        var calendar = 0
        val sections = mutableListOf<Section>()
        val dismissals = AtomicInteger()
    }

    private fun home(
        formFactor: FormFactor,
        width: Int = 1280,
        height: Int = 1400,
        upcoming: ((HttpExchange) -> String)? = { this.upcoming },
        menu: List<MenuEntry> = defaultMenu(isKids = false),
        test: DesktopComposeUiTest.(Opened) -> Unit,
    ) = runUiTest(width = width, height = height) {
        val opened = Opened()
        val routes = buildMap<String, (HttpExchange) -> String> {
            put("/api/v1/admin/discover") { _ -> discover }
            put("/api/v1/admin/up-next/dismiss") { _ -> opened.dismissals.incrementAndGet(); "{}" }
            if (upcoming != null) put("/api/v1/admin/up-next/upcoming", upcoming)
        }
        StubServer(routes).use { stub ->
            DataCache.clear()
            val api = KobblerApi(slowDismissals(), stub.url, "token")
            setContent {
                KobappTheme(formFactor = formFactor) {
                    val dimens = if (formFactor == FormFactor.Phone) KobappDimens() else wideDimens(KobappDimens(), width.dp, tv = formFactor == FormFactor.TV)
                    CompositionLocalProvider(LocalKobappDimens provides dimens) {
                        HomeScreen(
                            api = api,
                            formFactor = formFactor,
                            menu = menu,
                            onUpcomingClick = { opened.item = it },
                            onOpenSection = { opened.sections += it; if (it == Section.Calendar) opened.calendar++ },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { shown("Queued 1") }
            test(opened)
        }
    }

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `coming up sits below recently added and opens the episode or the calendar`() {
        for (formFactor in FormFactor.entries) home(formFactor) { opened ->
            onNodeWithText("Tomorrow").assertExists()
            onNodeWithText("S2 E1 · Return").assertExists()
            val strip = onNodeWithText("Coming up").getUnclippedBoundsInRoot().top
            val recent = onNodeWithText("Recently added to your library").getUnclippedBoundsInRoot().top
            assertTrue(strip > recent, "$formFactor: Coming up at $strip, Recently added at $recent")

            onNodeWithText("Next Show").performClick()
            onNodeWithText("Calendar").performClick()
            waitForIdle()
            assertEquals("/tv/episodes/e1", opened.item?.link, "$formFactor")
            assertEquals(1, opened.calendar, "$formFactor")
        }
    }

    @Test
    fun `not interested takes the card away and tells the server`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop)) home(formFactor) { opened ->
            onNodeWithText("Next Show").performTouchInput { longClick() }
            onNodeWithText("Not interested").performClick()
            waitUntil("$formFactor: the server is told", UiTimeoutMs) { opened.dismissals.get() == 1 }
            waitUntil("$formFactor: the emptied strip goes", UiTimeoutMs) { !shown("Next Show") && !shown("Coming up") }
        }
    }

    @Test
    fun `home shows without the strip when nothing is coming or the server cannot say`() {
        for (answer in listOf<((HttpExchange) -> String)?>(null, { _ -> """{"items":[]}""" })) home(FormFactor.TV, upcoming = answer) {
            assertTrue(shown("Recent 1") && !shown("Coming up"))
        }
    }

    @Test
    fun `recently added ends in the pages that have all of what is in it`() {
        for (formFactor in FormFactor.entries) home(formFactor) { opened ->
            onNodeWithText("All movies").performClick()
            assertEquals(listOf(Section.Movies), opened.sections, "$formFactor")
            assertTrue(!shown("All shows"), "$formFactor: no show was added")
        }
        home(FormFactor.Desktop, menu = defaultMenu(isKids = false).withHidden("movies", true)) {
            assertTrue(shown("Recent 1") && !shown("All movies"))
        }
    }

    @Test
    fun `a hidden calendar gets no card`() =
        home(FormFactor.Desktop, menu = defaultMenu(isKids = false).withHidden("calendar", true)) {
            assertTrue(shown("Next Show") && !shown("Calendar"))
        }

    @Test
    fun `days are named while they are near`() {
        val today = LocalDate(2026, 12, 25)
        val labels = listOf(0, 1, 2, 6, 7, 40).map { comingLabel(today.plus(it, DateTimeUnit.DAY), today) }
        assertEquals(listOf("Today", "Tomorrow", "Sunday", "Thursday", "1 Jan 2027", "3 Feb 2027"), labels)
    }
}
