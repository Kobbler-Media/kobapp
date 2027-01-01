package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.ui.detail.ChooseStreamLabel
import dev.kobbler.app.ui.player.GlobalPlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val FIRST_MENU = "Episode 1 options"

/**
 * Whatever the remote just pressed on the show page — a stream picker, a want, a dialog —
 * focus has to come back somewhere the D-pad can move from once it is done.
 */
@OptIn(ExperimentalTestApi::class)
class ShowFocusReturnTest {

    private val streamable = showJson(inLibrary = { s, _ -> s < 3 })

    private val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        "/api/v1/admin/stream/search" to { _ ->
            """{"options":[{"id":"o1","release_title":"Remote.Show.S03E01.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}"""
        },
        "/api/v1/admin/tv/episodes/e3-1/want" to { _ -> "{}" },
        "/api/v1/admin/tv/episodes/e3-2/want" to { _ -> "{}" },
        "/api/v1/admin/tv/episodes/bulk" to { _ -> """{"episodes_affected":1}""" },
    )

    private fun streamablePage(json: String = streamable, width: Int = 960, test: DesktopComposeUiTest.() -> Unit) =
        showPage(json = json, routes = routes, canStream = true, width = width) { test() }

    private fun DesktopComposeUiTest.pickFrom(menu: String, option: String) {
        moveUntil(Key.DirectionRight, { it == menu })
        assertEquals(menu, focusedText())
        press(Key.Enter)
        waitUntil("the menu", UiTimeoutMs) { focusedText() != menu }
        moveUntil(Key.DirectionDown, { it == option }, maxSteps = 10)
        assertEquals(option, focusedText())
        press(Key.Enter)
    }

    private fun DesktopComposeUiTest.pickFromFirstEpisode(option: String) {
        press(Key.DirectionDown)
        assertEquals("Season 3", focusedText())
        moveUntil(Key.DirectionDown, { it != "Season 3" })
        pickFrom(FIRST_MENU, option)
    }

    private fun DesktopComposeUiTest.awaitText(text: String) =
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `closing an episode's stream options returns to the button that opened them`() = streamablePage {
        pickFromFirstEpisode(ChooseStreamLabel)
        waitUntil(timeoutMillis = UiTimeoutMs) { focusedText()?.contains("Remote.Show.S03E01.1080p") == true }
        press(Key.Back)
        assertFocusSettlesOn(FIRST_MENU)
    }

    @Test
    fun `wanting an episode from its menu goes back to its row, whose menu stops wanting it`() = streamablePage {
        pickFromFirstEpisode("Want this episode")
        assertFocusSettlesOn(FIRST_MENU)
        pickFrom(FIRST_MENU, "Stop looking for it")
        assertFocusSettlesOn(FIRST_MENU)
    }

    @Test
    fun `wanting the next episode from More returns to More`() =
        streamablePage(showJson(inLibrary = { s, _ -> s < 3 }, position = 0), width = 1700) {
        pickFrom("More", "Want S3 E2")
        assertFocusSettlesOn("More")
    }

    @Test
    fun `cancelling the want dialog returns to More, which opened it`() = streamablePage(width = 1700) {
        pickFrom("More", "Want")
        awaitText("Want this show")
        press(Key.Back)
        assertFocusSettlesOn("More")
    }

    @Test
    fun `the player covering the page from an episode's play control hands focus back when it closes`() {
        val gps = GlobalPlayerState()
        val androidFocus = AndroidLikeFocus()
        showPage(gps = gps, androidFocus = androidFocus) {
            press(Key.DirectionDown)
            moveUntil(Key.DirectionDown, { it != "Season 3" })
            val play = focusedText()
            assertTrue(play?.startsWith("Play episode 1") == true, "not on the episode's play control: $play")
            androidFocus.regrabs = 0

            runOnIdle { gps.isFullscreen = true }
            mainClock.advanceTimeBy(500)
            waitForIdle()
            assertTrue(androidFocus.regrabs < AndroidLikeFocus.MAX_REGRABS, "eviction recursed ${androidFocus.regrabs} times")
            assertEquals(null, focusedText(), "focus stayed on the covered page")

            runOnIdle { gps.isFullscreen = false }
            assertFocusSettlesOn(play!!)
        }
    }
}
