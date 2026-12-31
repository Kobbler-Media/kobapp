package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.onAllNodesWithContentDescription
import dev.kobbler.app.runUiTest
import dev.kobbler.app.UiTimeoutMs
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.detail.tvshow.assertFocusSettlesOn
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.moveUntil
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A show the library does not have, opened from Discover, laid out as its library page
 * would be: one action to start watching, and the season it starts in already open.
 */
@OptIn(ExperimentalTestApi::class)
class DiscoverShowPageTest {

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover/tv/tmdb/97951" to { _ ->
            """{"media_type":"tv","provider":"tmdb","details":{"title":"Mayor of Kingstown","year":2021,
               "identifiers":{"tmdb_id":"97951","imdb_id":"tt4489382"},
               "seasons":[{"season_number":0,"title":"Specials","episode_count":2},
                          {"season_number":1,"title":"Season 1","episode_count":10},
                          {"season_number":2,"title":"Season 2","episode_count":10}]}}"""
        },
        "/api/v1/admin/discover/tv/tmdb/97951/season/1" to { _ ->
            """{"episodes":[{"episode_number":1,"title":"The Mayor","description":"Mike runs the town."},
                            {"episode_number":2,"title":"The Price of Doing Business"}]}"""
        },
        "/api/v1/admin/stream/search" to { _ -> """{"options":[{"id":"o1","release_title":"Mayor.of.Kingstown.S01E01.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}""" },
        "/api/v1/library/stats" to { _ -> """{"kobload_configured":true}""" },
    )

    private fun discoverPage(
        extraRoutes: Map<String, (HttpExchange) -> String> = emptyMap(),
        test: DesktopComposeUiTest.(StubServer) -> Unit,
    ) =
        runUiTest(width = 1280, height = 720) {
            DataCache.clear()
            StubServer(routes + extraRoutes).use { stub ->
                val nav = NavigationState()
                val api = KobblerApi(HttpClient(), stub.url, "token")
                // Probed before the page opens, as the app does at sign-in: a probe landing
                // after entry swaps the primary action out from under the focus it was given.
                runBlocking { api.checkStreamingAvailability() }
                setContent {
                    val auth = AuthState(rememberCoroutineScope(), FormFactor.TV)
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                        KobappTheme(formFactor = FormFactor.TV) {
                            DesktopScaffold(
                                nav = nav,
                                navConfig = defaultNavConfig,
                                api = api,
                                formFactor = FormFactor.TV,
                                player = null,
                                gps = GlobalPlayerState(),
                            )
                        }
                    }
                }
                mainClock.advanceTimeBy(1_000)
                runOnIdle { nav.navigate(Destination.DiscoverItemDetail("tv", "tmdb", "97951")) }
                waitUntil(timeoutMillis = UiTimeoutMs) { focusedText() != null }
                test(stub)
            }
        }

    @Test
    fun `entry focus is the stream action, naming the first episode`() = discoverPage {
        waitUntil(timeoutMillis = UiTimeoutMs) { focusedText() == "Stream S1 E1" }
    }

    @Test
    fun `the first season is open without asking`() = discoverPage {
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("The Mayor").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("The Mayor").assertIsDisplayed()
        onNodeWithText("Mike runs the town.").assertIsDisplayed()
    }

    @Test
    fun `the stream action searches for that episode`() = discoverPage { stub ->
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("S1 E1").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("S1 E1").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { "/api/v1/admin/stream/search" in stub.requestBodies }
        val search = Json.parseToJsonElement(stub.requestBodies.getValue("/api/v1/admin/stream/search")).jsonObject
        assertEquals(1, search["season"]?.jsonPrimitive?.int)
        assertEquals(1, search["episode"]?.jsonPrimitive?.int)
        assertTrue(search["tmdb_id"] != null)
    }

    @Test
    fun `down from a season tab far along the strip lands on that season's first episode`() {
        val seasons = 1..12
        val longShow = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/discover/tv/tmdb/97951" to { _ ->
                val list = seasons.joinToString(",") { """{"season_number":$it,"title":"Season $it","episode_count":3}""" }
                """{"media_type":"tv","provider":"tmdb","details":{"title":"Mayor of Kingstown","year":2021,
                   "identifiers":{"tmdb_id":"97951"},"seasons":[$list]}}"""
            },
        ) + seasons.associate { n ->
            "/api/v1/admin/discover/tv/tmdb/97951/season/$n" to { _: HttpExchange ->
                """{"episodes":[{"episode_number":1,"title":"S${n}E1 title"},{"episode_number":2,"title":"S${n}E2 title"}]}"""
            }
        }
        for (season in listOf(6, 10, 12)) discoverPage(longShow) {
            moveUntil(Key.DirectionDown, { it?.startsWith("Season") == true })
            moveUntil(Key.DirectionRight, { it == "Season $season" }, maxSteps = 12)
            assertEquals("Season $season", focusedText())
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("S${season}E1 title").fetchSemanticsNodes().isNotEmpty() }
            press(Key.DirectionDown)
            val landed = focusedText()
            assertTrue(landed?.contains("S${season}E1 title") == true, "down from Season $season landed on $landed")
        }
    }

    @Test
    fun `closing an episode's stream options returns to the button that opened them`() = discoverPage {
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("The Mayor").fetchSemanticsNodes().isNotEmpty() }
        moveUntil(Key.DirectionDown, { it?.contains("The Mayor") == true })
        moveUntil(Key.DirectionRight, { it == "Stream options" })
        assertEquals("Stream options", focusedText())
        press(Key.Enter)
        waitUntil(timeoutMillis = UiTimeoutMs) { focusedText()?.contains("Mayor.of.Kingstown.S01E01.1080p") == true }
        press(Key.Back)
        assertFocusSettlesOn("Stream options")
    }

    @Test
    fun `an episode can be wanted from its row`() = discoverPage(mapOf("/api/v1/admin/discover/want-episode" to { _ -> """{"episode_id":"lib-2"}""" })) { stub ->
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithContentDescription("Want episode").fetchSemanticsNodes().size == 2 }
        onAllNodesWithContentDescription("Want episode")[1].performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { "/api/v1/admin/discover/want-episode" in stub.requestBodies }
        val want = Json.parseToJsonElement(stub.requestBodies.getValue("/api/v1/admin/discover/want-episode")).jsonObject
        assertEquals(1 to 2, want["season_number"]?.jsonPrimitive?.int to want["episode_number"]?.jsonPrimitive?.int)
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithContentDescription("Want episode").fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun `an episode wanted from its row can be let go of again`() {
        val bulk = "/api/v1/admin/tv/episodes/bulk"
        for (refused in listOf(false, true)) discoverPage(
            mapOf(
                "/api/v1/admin/discover/want-episode" to { _ -> """{"show_id":"s1","season_id":"se1","episode_id":"lib-2"}""" },
                *(if (refused) emptyArray() else arrayOf(bulk to { _: HttpExchange -> """{"updated":1}""" })),
            ),
        ) { stub ->
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithContentDescription("Want episode").fetchSemanticsNodes().size == 2 }
            onAllNodesWithContentDescription("Want episode")[1].performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Added to wanted").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithContentDescription("Stop wanting episode")[0].performClick()
            waitUntil("asked, refused $refused", UiTimeoutMs) { stub.requestBodies[bulk]?.contains("lib-2") == true }
            waitUntil("shown, refused $refused", UiTimeoutMs) {
                onAllNodesWithContentDescription("Want episode").fetchSemanticsNodes().size == if (refused) 1 else 2
            }
        }
    }
}
