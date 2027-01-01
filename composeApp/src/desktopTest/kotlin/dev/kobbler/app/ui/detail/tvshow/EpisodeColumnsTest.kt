package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.player.GlobalPlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Episodes stand in two columns where the web sets them so, and the arrows follow. */
@OptIn(ExperimentalTestApi::class)
class EpisodeColumnsTest {

    private val episodeCount = 25
    private val twoColumns = 1668
    private val long = "A long stretch of words about it that goes on for a good while. ".repeat(8)

    private fun words(n: Int) = if (n % 2 == 0) long else "Short."

    private val season = (1..episodeCount).joinToString(",", """{"id":"season-1","season_identifier":"1","season_sort_order":1,"episodes":[""", "]}") {
        """{"id":"e$it","episode_identifier":"$it","episode_sort_order":$it,"title":"Episode $it","description":"${words(it)}","runtime":45,"is_in_library":true}"""
    }
    private val library = Destination.TvShowDetail("show-1")
    private val discover = Destination.DiscoverItemDetail("tv", "tmdb", "77")
    private val routes: Map<String, (HttpExchange) -> String> = mapOf(
        SHOW_PATH to """{"id":"show-1","title":"Show","year":2015,"seasons":[$season]}""",
        "/api/v1/admin/discover/tv/tmdb/77" to """{"media_type":"tv","provider":"tmdb","details":{"title":"Show","year":2015,"identifiers":{"tmdb_id":"77"},"seasons":[{"season_number":1,"title":"Season 1","episode_count":$episodeCount}]}}""",
        "/api/v1/admin/discover/tv/tmdb/77/season/1" to (1..episodeCount).joinToString(",", """{"episodes":[""", "]}") { """{"episode_number":$it,"title":"Episode $it","description":"${words(it)}"}""" },
    ).mapValues { (_, body) -> { _: HttpExchange -> body } }

    private fun page(
        destination: Destination = library,
        formFactor: FormFactor = FormFactor.Desktop,
        width: Int = twoColumns,
        nav: NavigationState = NavigationState(),
        gps: GlobalPlayerState = GlobalPlayerState(),
        test: DesktopComposeUiTest.() -> Unit,
    ) = detailPage(destination, routes, canStream = true, nav = nav, gps = gps, formFactor = formFactor, width = width, height = 1200) {
        waitUntil("the episodes", UiTimeoutMs) { onAllNodesWithContentDescription("Play episode 1").fetchSemanticsNodes().isNotEmpty() }
        waitUntil("the lead has focus, not ${focusedText()}", UiTimeoutMs) { focusedText()?.let { it.startsWith("Play S1") || it.startsWith("Stream S1") } == true }
        test()
    }

    private fun DesktopComposeUiTest.still(n: Int): DpRect = onNodeWithContentDescription("Play episode $n").getUnclippedBoundsInRoot()

    /** A still says what it plays, over whatever is written on the picture. */
    private fun DesktopComposeUiTest.focusedControl(): String? =
        onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()?.config
            ?.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull { it.startsWith("Play episode") } ?: focusedText()

    private fun DesktopComposeUiTest.downTo(n: Int) {
        var steps = 0
        while (focusedControl() != "Play episode $n" && steps++ < 14) press(Key.DirectionDown)
        assertEquals("Play episode $n", focusedControl())
    }

    private fun DesktopComposeUiTest.assertFocusAfter(key: Key, expected: String) {
        press(key)
        assertTrue(focusedControl()?.startsWith(expected) == true, "$key went to ${focusedControl()}, not $expected")
    }

    @Test
    fun `two columns from the web's own width, on a desktop alone`() {
        val cases = listOf(
            Triple(FormFactor.Desktop, twoColumns, 2), Triple(FormFactor.Desktop, twoColumns - 1, 1), Triple(FormFactor.Desktop, 2400, 2),
            Triple(FormFactor.TV, 1920, 1), Triple(FormFactor.Phone, 1920, 1),
        )
        for (destination in listOf(library, discover)) for ((formFactor, width, columns) in cases) page(destination, formFactor, width) {
            val beside = still(2).left > still(1).right && still(2).top == still(1).top
            assertEquals(columns == 2, beside, "$destination on $formFactor at $width: ${still(1)} ${still(2)}")
        }
    }

    @Test
    fun `rows of unequal height start level, in columns of one width`() = page {
        for (n in 1..5 step 2) assertEquals(still(n).top, still(n + 1).top)
        val (first, second, third, fourth) = listOf(1, 2, 3, 4).map { still(it) }
        assertEquals(first.left, third.left)
        assertEquals(second.left, fourth.left)
        assertTrue(third.top > first.bottom)
        val column = (twoColumns - 72 - 28 * 2 - 40) / 2
        assertEquals((column + 40).dp, second.left - first.left)
    }

    @Test
    fun `left and right go through both columns, and up and down keep to one`() {
        for (destination in listOf(library, discover)) page(destination) {
            downTo(1)
            for (stop in listOf("Episode 1", "Episode 1 options", "Play episode 2", "Episode 2", "Episode 2 options", "Episode 2 options")) assertFocusAfter(Key.DirectionRight, stop)
            for (stop in listOf("Episode 2", "Play episode 2")) assertFocusAfter(Key.DirectionLeft, stop)
            for (stop in listOf("Play episode 4", "Play episode 6")) assertFocusAfter(Key.DirectionDown, stop)
            assertFocusAfter(Key.DirectionRight, "Episode 6")
            assertFocusAfter(Key.DirectionDown, "Episode 8")
            assertFocusAfter(Key.DirectionUp, "Episode 6")
            for (stop in listOf("Play episode 6", "Episode 5 options")) assertFocusAfter(Key.DirectionLeft, stop)
            for (stop in listOf("Episode 3 options", "Episode 1 options")) assertFocusAfter(Key.DirectionUp, stop)
        }
    }

    @Test
    fun `up from either column is the season`() {
        for (rights in listOf(0, 3)) page {
            downTo(1)
            repeat(rights) { press(Key.DirectionRight) }
            assertFocusAfter(Key.DirectionUp, "Season 1")
            assertFocusAfter(Key.DirectionDown, "Play episode 1")
        }
    }

    @Test
    fun `an odd last episode is come to from both columns and is the end of its row`() = page {
        downTo(1)
        repeat(3) { press(Key.DirectionRight) }
        downTo(24)
        assertFocusAfter(Key.DirectionDown, "Episode 25")
        repeat(2) { press(Key.DirectionRight) }
        assertEquals("Episode 25 options", focusedText())
    }

    @Test
    fun `focus returns to an episode far down the second column`() {
        val nav = NavigationState()
        page(nav = nav) {
            downTo(1)
            repeat(3) { press(Key.DirectionRight) }
            downTo(20)
            runOnIdle { nav.navigate(Destination.TvShowDetail("show-2")) }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            runOnIdle { nav.goBack() }
            assertFocusSettlesOn("Play episode 20")
        }
    }
}
