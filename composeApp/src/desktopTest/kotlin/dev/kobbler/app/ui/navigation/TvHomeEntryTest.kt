package dev.kobbler.app.ui.navigation

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.home.HomeBillboardPlayTag
import dev.kobbler.app.ui.dashboard.home.HomeHeroTag
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A remote starts Home on the hero's own button, with the hero in view. */
@OptIn(ExperimentalTestApi::class)
class TvHomeEntryTest {

    private val discover = "/api/v1/admin/discover"

    private fun film(id: Int, progress: Int = 0, subtitle: String = "2024") =
        """{"media_type":"movie","media_id":"m$id","title":"Queued $id","subtitle":"$subtitle","link":"/movies/m$id","progress_percent":$progress}"""

    private fun home(vararg films: String) =
        """{"watch_next":[${films.joinToString(",")}],"recently_added":[{"item_type":"movie","id":"r1","title":"Recent 1","subtitle":"2024","link":"/movies/r1"}],"sections":[]}"""

    private fun onHome(answer: (HttpExchange) -> String, test: TvRemote.() -> Unit) = onTv(tvPageRoutes + (discover to answer), test)

    private fun TvRemote.awaitOn(what: String) = ui.waitUntil("$what has focus", UiTimeoutMs) { settle(100); focused().orEmpty().startsWith(what) }

    private fun TvRemote.assertHeroWhole() {
        ui.onNodeWithTag(HomeBillboardPlayTag).assertIsFocused()
        assertEquals(0.dp, ui.onNodeWithTag(HomeHeroTag).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `rows that arrive late still leave focus on the hero's button`() {
        val arrived = CountDownLatch(1)
        onHome({ arrived.await(); home(film(1, 40), film(2)) }) {
            settle(3_000)
            arrived.countDown()
            awaitOn("Resume")
            settle(2_000)
            assertHeroWhole()
        }
    }

    @Test
    fun `with nothing in Up next it is the hero's More info`() = onHome({ home() }) {
        awaitOn("More info")
        assertHeroWhole()
    }

    @Test
    fun `down goes to Up next and up comes back to the hero`() = onHome({ home(film(1, 40), film(2)) }) {
        awaitOn("Resume")
        press(Key.DirectionDown)
        ui.onNodeWithTag("upnext-card.0").assertIsFocused()
        press(Key.DirectionRight)
        press(Key.DirectionUp)
        assertHeroWhole()
        assertTrue(shows("Play"), "the hero is about the card Up was pressed on")
    }

    @Test
    fun `back from a title the hero opened, it is still about that title`() = onHome({ home(film(1, 40), film(2)) }) {
        awaitOn("Resume")
        for (key in listOf(Key.DirectionDown, Key.DirectionRight, Key.DirectionUp, Key.DirectionRight)) press(key)
        assertEquals("Details", focused())
        press(Key.Enter)
        assertEquals(Destination.MovieDetail("m2", autoPlay = false), nav.current)
        press(Key.Escape)
        awaitOn("Details")
        assertTrue(shows("Play"), "the hero went back to the first title")
    }

    @Test
    fun `coming in from the menu starts on the first title again, not the one left there`() = onHome({ home(film(1, 40), film(2)) }) {
        awaitOn("Resume")
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        press(Key.Escape)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        awaitOn("Resume")
        assertHeroWhole()
    }

    @Test
    fun `a refetch that reorders Up next leaves the focused button on its title`() {
        var films = arrayOf(film(1, 40), film(2))
        onHome({ home(*films) }) {
            awaitOn("Resume")
            films = arrayOf(film(2), film(1, 50, subtitle = "2024 - extended"))
            ui.runOnUiThread { DataCache.invalidate("home") }
            ui.waitUntil("the new order", UiTimeoutMs) {
                settle(100)
                ui.onNodeWithTag("upnext-card.0").fetchSemanticsNode().let { it.config.toString() + it.children.joinToString { c -> c.config.toString() } }.contains("Queued 2")
            }
            settle(1_000)
            assertTrue(focused().orEmpty().startsWith("Resume"), "on ${focused()}")
        }
    }
}
