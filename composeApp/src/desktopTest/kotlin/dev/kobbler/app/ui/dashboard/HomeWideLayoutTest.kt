package dev.kobbler.app.ui.dashboard

import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import dev.kobbler.app.runUiTest
import dev.kobbler.app.UiTimeoutMs
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import androidx.compose.runtime.CompositionLocalProvider
import dev.kobbler.app.theme.KobappDimens
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalKobappDimens
import dev.kobbler.app.ui.components.BackdropArtTag
import dev.kobbler.app.ui.navigation.wideDimens
import dev.kobbler.app.ui.dashboard.home.HomeWide
import dev.kobbler.app.ui.dashboard.home.RecentCardTag
import dev.kobbler.app.ui.dashboard.home.UpNextCardTag
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Home's first screen is Up Next and the newest arrivals, with the picture behind them rather than above. */
@OptIn(ExperimentalTestApi::class)
class HomeWideLayoutTest {

    private val discover = buildString {
        append("""{"watch_next":[""")
        append((1..4).joinToString(",") {
            """{"media_type":"movie","media_id":"m$it","title":"Queued $it","link":"/movies/m$it","progress_percent":40,"position_seconds":60}"""
        })
        append("""],"recently_added":[""")
        append((1..8).joinToString(",") {
            """{"item_type":"movie","id":"r$it","title":"Recent $it","subtitle":"2024","link":"/movies/r$it"}"""
        })
        append("""],"sections":[""")
        append((1..6).joinToString(",") { section ->
            val items = (1..8).joinToString(",") {
                """{"provider":"tmdb","provider_id":"$section-$it","media_type":"movie","title":"Pick $section.$it","year":2024,"backdrop_url":"/img/$section-$it"}"""
            }
            """{"title":"Shelf $section","section_key":"movie_shelf_$section","sort_order":$section,"items":[$items]}"""
        })
        append("]}")
    }

    private lateinit var server: StubServer

    private fun home(formFactor: FormFactor, width: Int, height: Int, test: DesktopComposeUiTest.() -> Unit) =
        runUiTest(width = width, height = height) {
            StubServer(mapOf("/api/v1/admin/discover" to { _ -> discover })).use { stub ->
                server = stub
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val homeData = kotlinx.coroutines.runBlocking { api.getDiscover() }
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        CompositionLocalProvider(LocalKobappDimens provides wideDimens(KobappDimens(), width.dp, tv = formFactor == FormFactor.TV)) {
                            HomeWide(
                                homeData = homeData,
                                api = api,
                                onContinueClick = {},
                                onRecentClick = {},
                                onDiscoverItemClick = {},
                            )
                        }
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Recent 1").fetchSemanticsNodes().isNotEmpty() }
                waitForIdle()
                test()
            }
        }

    @Test
    fun `tv shows recently added without scrolling`() = home(FormFactor.TV, width = 960, height = 540) {
        val top = onAllNodesWithText("Recent 1").onFirst().getUnclippedBoundsInRoot().top
        assertTrue(top < 540.dp, "Recently added starts at $top of a 540dp screen")
    }

    @Test
    fun `up next cards show the whole backdrop, on a TV within the width of a sideways poster`() {
        for ((formFactor, width, height) in listOf(Triple(FormFactor.Desktop, 1920, 1080), Triple(FormFactor.TV, 960, 540))) {
            home(formFactor, width, height) {
                val card = onNodeWithTag("$UpNextCardTag.1").getUnclippedBoundsInRoot()
                val poster = onNodeWithTag("$RecentCardTag.1").getUnclippedBoundsInRoot()
                if (formFactor == FormFactor.TV) assertEquals(poster.width.value * 1.5f, card.width.value, 2f, "card $card against poster $poster")
                assertEquals(card.width.value * 9f / 16f, card.height.value, 2f, "$formFactor: card $card against poster $poster")
            }
        }
    }

    @Test
    fun `the hero follows the focused card, whatever row it is in`() = home(FormFactor.TV, width = 960, height = 540) {
        assertTrue(onAllNodesWithText("More info").fetchSemanticsNodes().isEmpty())
        onAllNodesWithText("Recent 1").onFirst().performSemanticsAction(SemanticsActions.RequestFocus)
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("More info").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithText("Recent 1").fetchSemanticsNodes().size > 1, "the hero does not name the card")
    }

    /** The backdrop stays put and keeps following focus however far down the rows go. */
    @Test
    fun `the backdrop shows behind the rows far down the page`() = home(FormFactor.TV, width = 960, height = 540) {
        onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(7)
        onAllNodesWithText("Pick 6.1").onFirst().performSemanticsAction(SemanticsActions.RequestFocus)
        waitUntil("the picture of the title pointed at", UiTimeoutMs) {
            mainClock.advanceTimeBy(500)
            waitForIdle()
            "/img/6-1" in server.requestBodies
        }
        assertTrue(onAllNodesWithTag(BackdropArtTag).onLast().getUnclippedBoundsInRoot().top == 0.dp, "the backdrop scrolled away with the rows")
    }
}
