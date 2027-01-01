package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.runUiTest
import dev.kobbler.app.UiTimeoutMs
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.dashboard.home.HeroButton
import dev.kobbler.app.ui.dashboard.home.HomeBillboard
import dev.kobbler.app.ui.dashboard.home.HomeBillboardDetailsTag
import dev.kobbler.app.ui.dashboard.home.HomeBillboardPlayTag
import dev.kobbler.app.ui.dashboard.home.HomeBillboardProgressTag
import dev.kobbler.app.ui.dashboard.home.HomeHero
import dev.kobbler.app.ui.dashboard.home.HomeHeroTag
import dev.kobbler.app.ui.dashboard.home.UpNextCardTag
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.performSemanticsAction
import dev.kobbler.app.ui.dashboard.home.HomeWide
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappDimensDefault
import kotlin.test.assertEquals

/** The billboard above Up Next describes the focused card and offers Play and its details page. */
@OptIn(ExperimentalTestApi::class)
class HomeBillboardTest {

    private val fresh = """{"media_type":"movie","media_id":"m1","title":"Fresh","link":"/movies/m1"}"""
    private val reading = """{"media_type":"book","media_id":"b1","title":"Reading","link":"/library/books/b1","progress_percent":25}"""
    private val following =
        """{"media_type":"episode","media_id":"e1","title":"Following","subtitle":"S1E2 - Pilot","link":"/tv/episodes/e1",""" +
            """"progress_percent":40,"position_seconds":1200,"duration_seconds":3000}"""

    private fun discover(vararg items: String) =
        """{"watch_next":[${items.joinToString(",")}],""" +
            """"recently_added":[{"item_type":"movie","id":"r1","title":"Recent 1","subtitle":"2024","link":"/movies/r1"}],"sections":[]}"""

    private fun home(
        first: String = discover(fresh, reading, following),
        later: String = first,
        test: DesktopComposeUiTest.(nav: NavigationState, discoverHits: AtomicInteger) -> Unit,
    ) = runUiTest(width = 960, height = 540) {
        DataCache.clear()
        val hits = AtomicInteger()
        StubServer(mapOf("/api/v1/admin/discover" to { _ -> if (hits.incrementAndGet() == 1) first else later })).use { stub ->
            val nav = NavigationState()
            setContent {
                val auth = AuthState(rememberCoroutineScope(), FormFactor.TV)
                CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.TV) {
                        DesktopScaffold(
                            nav = nav,
                            navConfig = defaultNavConfig,
                            api = KobblerApi(HttpClient(), stub.url, "token"),
                            formFactor = FormFactor.TV,
                            player = null,
                            gps = GlobalPlayerState(),
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithTag("$UpNextCardTag.0").fetchSemanticsNodes().isNotEmpty() }
            waitUntil(timeoutMillis = UiTimeoutMs) { runCatching { onNodeWithTag(HomeBillboardPlayTag).assertIsFocused() }.isSuccess }
            press(listOf(Key.DirectionDown))
            onNodeWithTag("$UpNextCardTag.0").assertIsFocused()
            test(nav, hits)
        }
    }

    private fun DesktopComposeUiTest.press(keys: List<Key>) = keys.forEach {
        onRoot().performKeyInput { pressKey(it) }
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun DesktopComposeUiTest.billboard(tag: String, text: String) =
        onAllNodes(hasTestTag(tag) and hasAnyDescendant(hasText(text, substring = true)), useUnmergedTree = true).fetchSemanticsNodes().size == 1

    @Test
    fun `the billboard describes whichever up next card has focus`() = home { _, _ ->
        assertEquals(2, onAllNodesWithText("Fresh").fetchSemanticsNodes().size, "the billboard does not name the first card")
        check(billboard(HomeBillboardPlayTag, "Play")) { "an unstarted movie does not offer Play" }
        check(billboard(HomeBillboardDetailsTag, "Details")) { "a movie's details button is not 'Details'" }

        press(listOf(Key.DirectionRight))
        check(billboard(HomeBillboardPlayTag, "Read")) { "a book does not offer Read" }
        check(billboard(HomeBillboardDetailsTag, "Details")) { "a book has no details button" }
        check(billboard(HomeBillboardPlayTag, "Read · 25%")) { "a book with no duration does not show its percentage" }

        press(listOf(Key.DirectionRight))
        assertEquals(2, onAllNodesWithText("Following").fetchSemanticsNodes().size, "the billboard does not follow focus")
        check(onAllNodesWithText("S1 E2 · Pilot").fetchSemanticsNodes().isNotEmpty()) { "the episode line is missing" }
        check(onAllNodesWithText("S1 E2 · Pilot · 30m left").fetchSemanticsNodes().isNotEmpty()) { "the card does not say how much is left" }
        check(billboard(HomeBillboardPlayTag, "Resume")) { "a started episode does not offer Resume" }
        check(billboard(HomeBillboardDetailsTag, "Details")) { "an episode has no details button" }
        check(billboard(HomeBillboardPlayTag, "Resume · 30m")) { "the time left is not spelled out" }
    }

    @Test
    fun `the billboard says when an episode or film streams`() {
        val away = ""","is_in_library":false}"""
        home(discover(fresh.dropLast(1) + away, following.dropLast(1) + away, following.dropLast(1).replace("e1", "e2") + ""","is_in_library":true}""")) { _, _ ->
            check(billboard(HomeBillboardPlayTag, "Stream")) { "an unstarted film with no file does not offer Stream" }
            press(listOf(Key.DirectionRight))
            check(billboard(HomeBillboardPlayTag, "Resume")) { "a started episode with no file does not offer Resume stream" }
            press(listOf(Key.DirectionRight))
            check(billboard(HomeBillboardPlayTag, "Resume") && !billboard(HomeBillboardPlayTag, "stream")) { "an episode in the library reads as a stream" }
        }
    }

    @Test
    fun `stepping between items never moves the billboard`() = home { _, _ ->
        val places = List(3) { i ->
            if (i > 0) press(listOf(Key.DirectionRight))
            onNodeWithTag(HomeHeroTag).getUnclippedBoundsInRoot() to onNodeWithTag(HomeBillboardPlayTag).getUnclippedBoundsInRoot().let { Triple(it.left, it.top, it.bottom) }
        }
        assertEquals(places[0], places[1], "Play → Read moved the billboard")
        assertEquals(places[0], places[2], "Play → Resume moved the billboard")
    }

    /** The billboard has the whole width of the page; a title is only cut short where the page ends. */
    @Test
    fun `a long title runs to the page edge before it is cut short`() = home(
        first = discover("""{"media_type":"movie","media_id":"m9","title":"${"A Very Long Title Indeed ".repeat(4).trim()}","link":"/movies/m9"}"""),
    ) { _, _ ->
        val hero = onNodeWithTag(HomeHeroTag).getUnclippedBoundsInRoot()
        val title = onAllNodes(hasText("A Very Long Title", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().maxBy { it.boundsInRoot.top.let { top -> -top } }
        val right = with(density) { title.boundsInRoot.right.toDp() }
        check(right >= hero.right - KobappDimensDefault.pageGutterTv - 1.dp) { "the title stops at $right, short of the page edge in $hero" }
    }

    @Test
    fun `progress is a short line under the buttons, centred on them`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop, FormFactor.TV)) runUiTest(width = 960, height = 540) {
            val hero = HomeHero(Spotlight(title = "Film"), HeroButton("Resume") {}, HeroButton("Details") {}, progress = 0.4f, remaining = "28m")
            setContent { KobappTheme(formFactor = formFactor) { HomeBillboard(hero, 300.dp, onFocused = {}) } }
            val play = onNodeWithTag(HomeBillboardPlayTag).getUnclippedBoundsInRoot()
            val details = onNodeWithTag(HomeBillboardDetailsTag).getUnclippedBoundsInRoot()
            val line = onNodeWithTag(HomeBillboardProgressTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertEquals(play.top to play.bottom, details.top to details.bottom, "$formFactor: the buttons differ in height")
            check(line.top >= play.bottom && line.right - line.left < details.right - play.left) { "$formFactor: $line under $play and $details" }
            assertEquals(((play.left + details.right) / 2).value, ((line.left + line.right) / 2).value, 1f, "$formFactor: off centre")
        }
    }

    /** Whichever card Up is pressed from, and whichever button is nearer, the row is entered on Play. */
    @Test
    fun `up from any up next card lands on play`() {
        for (card in 0..2) home { _, _ ->
            press(List(card) { Key.DirectionRight } + Key.DirectionUp)
            onNodeWithTag(HomeBillboardPlayTag).assertIsFocused()
        }
    }

    @Test
    fun `play starts the item and details opens its page without playing`() {
        val cases = listOf(
            Triple(0, false, Destination.MovieDetail("m1", autoPlay = true)),
            Triple(0, true, Destination.MovieDetail("m1", autoPlay = false)),
            Triple(1, true, Destination.BookDetail("b1")),
            Triple(2, false, Destination.TvShowDetail("e1", autoPlay = true, isEpisodeId = true)),
            Triple(2, true, Destination.TvShowDetail("e1", autoPlay = false, isEpisodeId = true)),
        )
        for ((card, details, expected) in cases) home { nav, _ ->
            press(List(card) { Key.DirectionRight } + Key.DirectionUp)
            if (details) press(listOf(Key.DirectionRight))
            press(listOf(Key.Enter))
            waitUntil(timeoutMillis = UiTimeoutMs) { nav.current == expected }
        }
    }

    /** Coming back refetches, and the list can come back reordered while focus returns to Details. */
    @Test
    fun `a reordered up next keeps the billboard on the same item`() = runUiTest(width = 960, height = 540) {
        var response = discover(fresh, reading, following)
        StubServer(mapOf("/api/v1/admin/discover" to { _ -> response })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val homeData = mutableStateOf(runBlocking { api.getDiscover() })
            var detailsFor: String? = null
            lateinit var focusManager: FocusManager
            setContent {
                focusManager = LocalFocusManager.current
                KobappTheme(formFactor = FormFactor.TV) {
                    HomeWide(
                        homeData = homeData.value,
                        api = api,
                        onContinueClick = {},
                        onRecentClick = {},
                        onDiscoverItemClick = {},
                        onContinueDetails = { detailsFor = it.id },
                    )
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Following").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("$UpNextCardTag.2").performSemanticsAction(SemanticsActions.RequestFocus)
            runOnIdle { focusManager.moveFocus(FocusDirection.Up) }
            runOnIdle { focusManager.moveFocus(FocusDirection.Right) }
            onNodeWithTag(HomeBillboardDetailsTag).assertIsFocused()

            response = discover(following, fresh, reading)
            homeData.value = runBlocking { api.getDiscover() }
            waitForIdle()
            check(billboard(HomeBillboardPlayTag, "Resume")) { "the billboard moved off the episode" }
            onNodeWithTag(HomeBillboardDetailsTag).assertIsFocused()
            onNodeWithTag(HomeBillboardDetailsTag).performSemanticsAction(SemanticsActions.OnClick)
            assertEquals("e1", detailsFor, "Details opened the item now in the episode's old slot")
        }
    }
}
