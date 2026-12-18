package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BULK = "/api/v1/admin/tv/episodes/bulk"

/** The season strip's menu acts on the whole season in one request, as web-v2's bulk bar does. */
@OptIn(ExperimentalTestApi::class)
class SeasonBulkActionsTest {

    private fun showPage(
        json: String,
        canWant: Boolean = true,
        affected: Int = 3,
        autoWantDisabled: Boolean = false,
        test: DesktopComposeUiTest.(StubServer) -> Unit,
    ) = runUiTest(width = 1280, height = 900) {
        DataCache.clear()
        val routes = mapOf<String, (HttpExchange) -> String>(
            SHOW_PATH to { _ -> json },
            BULK to { _ -> """{"episodes_affected":$affected,"files_deleted":0,"auto_want_disabled":$autoWantDisabled}""" },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token", canWant = canWant)
            val show = runBlocking { api.getShow("show-1") }
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    TvShowDetailScreen(show = show, formFactor = FormFactor.Desktop, onBack = {}, onPlayEpisode = { _, _, _ -> }, api = api)
                }
            }
            waitForIdle()
            test(stub)
        }
    }

    private fun DesktopComposeUiTest.openSeasonMenu() {
        onNodeWithContentDescription("Season 3 options").performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.sent(stub: StubServer): Pair<String, List<String>> {
        waitUntil(timeoutMillis = UiTimeoutMs) { BULK in stub.requestBodies }
        val body = Json.parseToJsonElement(stub.requestBodies.getValue(BULK)).jsonObject
        return body.getValue("action").jsonPrimitive.content to body.getValue("episode_ids").jsonArray.map { it.jsonPrimitive.content }
    }

    private fun DesktopComposeUiTest.awaitText(text: String) =
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private val wantedSeason = showJson(inLibrary = { s, _ -> s < 3 }, wantStatus = { s, _ -> if (s == 3) "wanted" else "none" })

    @Test
    fun `a contributor unwants every wanted episode of the season`() = showPage(wantedSeason, autoWantDisabled = true) { stub ->
        openSeasonMenu()
        onNodeWithText("Unwant season 3").performClick()
        assertEquals("unwant" to listOf("e3-1", "e3-2", "e3-3"), sent(stub))
        awaitText("Stopped looking for 3 episodes. Auto-want is now off so they stay unwanted.")
    }

    @Test
    fun `a viewer is not offered unwant, but still marks the season watched`() = showPage(wantedSeason, canWant = false) { stub ->
        openSeasonMenu()
        onAllNodesWithText("Unwant season 3").assertCountEquals(0)
        onNodeWithText("Mark season 3 watched").performClick()
        assertEquals("mark_watched" to listOf("e3-1", "e3-2", "e3-3"), sent(stub))
        awaitText("Marked 3 episodes watched")
    }

    @Test
    fun `a season with nothing wanted offers no unwant`() = showPage(showJson()) {
        openSeasonMenu()
        onAllNodesWithText("Unwant season 3").assertCountEquals(0)
    }

    @Test
    fun `marking a season unwatched sends only the episodes watched now`() =
        showPage(showJson(watched = { s, e -> s < 3 || e == 2 }), affected = 1) { stub ->
            openSeasonMenu()
            onNodeWithText("Mark season 3 unwatched").performClick()
            assertEquals("mark_unwatched" to listOf("e3-2"), sent(stub))
            awaitText("Marked 1 episode unwatched")
        }

    @Test
    fun `a fully watched season offers unwatched but not watched`() = showPage(showJson(watched = { _, _ -> true })) {
        openSeasonMenu()
        onAllNodesWithText("Mark season 3 watched").assertCountEquals(0)
        onNodeWithText("Mark season 3 unwatched").assertExists()
    }
}
