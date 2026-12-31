package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NavigationChromeTest {

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover" to { _ -> """{"watch_next":[],"recently_added":[],"sections":[]}""" },
        "/api/v1/library/stats" to { _ -> """{"movies_count":1234}""" },
        "/api/v1/library/activity" to { _ -> """{"items":[{"id":"a1","event_kind":"watched","title":"Watched Slow Horses","created_at":"2026-10-22T10:00:00Z"}]}""" },
        "/api/v1/admin/notifications/inbox/unread-count" to { _ -> """{"count":3}""" },
        "/api/v1/admin/notifications/inbox" to { _ -> """{"notifications":[{"id":"n1","title":"Download finished","message":"Dune is ready","read":false}],"total":1}""" },
        "/api/v1/admin/movies" to { _ -> """{"items":[],"total_count":0}""" },
    )

    private fun DesktopComposeUiTest.await(text: String) =
        waitUntil(text, UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun DesktopComposeUiTest.bar(tab: String) = onNode(isSelectable() and hasText(tab))
    private fun DesktopComposeUiTest.lit() = onNode(isSelectable() and isSelected()).fetchSemanticsNode()

    private fun phone(test: DesktopComposeUiTest.(NavigationState) -> Unit) = app(FormFactor.Phone, 412, test)

    private fun app(formFactor: FormFactor, width: Int, test: DesktopComposeUiTest.(NavigationState) -> Unit) = runUiTest(width = width, height = 900) {
        DataCache.clear()
        StubServer(routes).use { stub ->
            val nav = NavigationState()
            setContent {
                val auth = AuthState(rememberCoroutineScope(), formFactor)
                CompositionLocalProvider(LocalAuthState provides auth) {
                    KobappTheme(formFactor = formFactor) {
                        val api = KobblerApi(HttpClient(), stub.url, "token")
                        if (formFactor == FormFactor.Phone) MobileScaffold(nav, defaultNavConfig, api, formFactor, null, GlobalPlayerState())
                        else DesktopScaffold(nav, defaultNavConfig, api, formFactor, null, GlobalPlayerState())
                    }
                }
            }
            test(nav)
        }
    }

    @Test
    fun `a section opened from Library keeps it lit and goes back to it`() = phone { nav ->
        bar("Library").performClick()
        await("1,234")
        onNodeWithText("Movies").performClick()
        runOnIdle { assertEquals(Destination.Tab.Movies, nav.current) }
        bar("Library").assertExists()
        assertEquals(lit().id, bar("Library").fetchSemanticsNode().id)
        onNodeWithContentDescription("Back").performClick()
        await("1,234")
    }

    @Test
    fun `More says what is unread and opens the inbox`() = phone { nav ->
        waitUntil("the unread mark", UiTimeoutMs) { onAllNodes(hasStateDescription("3 unread")).fetchSemanticsNodes().isNotEmpty() }
        bar("More").performClick()
        await("3 unread")
        onNodeWithText("Notifications").performClick()
        await("Dune is ready")
        runOnIdle { nav.goBack() }
        onAllNodesWithText("Activity").onFirst().performClick()
        await("Watched Slow Horses")
    }

    @Test
    fun `the avatar's menu leads to the inbox`() = app(FormFactor.Desktop, 1280) { nav ->
        onNodeWithText("K").performClick()
        await("Your profile")
        waitUntil("the count, beside Activity and in the menu", UiTimeoutMs) { onAllNodesWithText("3").fetchSemanticsNodes().size == 2 }
        onNodeWithText("Notifications").performClick()
        await("Dune is ready")
        runOnIdle { assertEquals(Destination.Tab.Activity, nav.current) }
    }

    @Test
    fun `Activity on a TV opens on what is unread`() = app(FormFactor.TV, 960) { nav ->
        waitUntil("the count", UiTimeoutMs) { nav.unread == 3 }
        mainClock.advanceTimeBy(1_000)
        runOnIdle { nav.navigate(Destination.Tab.Activity) }
        await("Dune is ready")
    }

    @Test
    fun `Search opens over the page`() = phone {
        bar("Search").performClick()
        waitForIdle()
        onNode(hasSetTextAction()).assertExists()
    }
}
