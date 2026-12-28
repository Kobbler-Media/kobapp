package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onFirst
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The inbox empties one notification at a time, or every read one at once. */
@OptIn(ExperimentalTestApi::class)
class NotificationsDeleteTest {
    private val calls = CopyOnWriteArrayList<String>()
    private val inbox = """{"notifications":[
        {"id":"n1","title":"Heat arrived","message":"Ready to watch","read":false},
        {"id":"n2","title":"Dune arrived","message":"Ready to read","read":true},
        {"id":"n3","title":"Dark failed","message":"No release found","read":true}
    ],"total":3}"""

    private fun record(ex: HttpExchange, reply: String = ""): String {
        calls += "${ex.requestMethod} ${ex.requestURI.path.removePrefix("/api/v1/admin/notifications/inbox")}"
        return reply
    }

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/notifications/inbox" to { _ -> inbox },
        "/api/v1/admin/notifications/inbox/n1" to { ex -> record(ex) },
        "/api/v1/admin/notifications/inbox/n2" to { ex -> record(ex) },
        "/api/v1/admin/notifications/inbox/read" to { ex -> record(ex, """{"deleted":2}""") },
    )

    private fun inbox(formFactor: FormFactor, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = 1280, height = 900) {
        DataCache.clear()
        StubServer(routes).use { stub ->
            setContent {
                KobappTheme(formFactor = formFactor) {
                    NotificationsScreen(KobblerApi(HttpClient(), stub.url, "token"), formFactor = formFactor)
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { has("Heat arrived") }
            test()
        }
    }

    private fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `a click or tap on delete removes that notification`() = inbox(FormFactor.Desktop) {
        onNodeWithContentDescription("Delete Dune arrived").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !has("Dune arrived") }
        assertEquals(listOf("DELETE /n2"), calls.toList())
        assertTrue(has("Heat arrived"))
    }

    @Test
    fun `on a remote, right from a notification reaches its delete`() = runUiTest(width = 960, height = 540) {
        DataCache.clear()
        StubServer(routes).use { stub ->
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
            mainClock.advanceTimeBy(1_000)
            runOnIdle { nav.navigate(Destination.Tab.Activity) }
            waitUntil(timeoutMillis = UiTimeoutMs) { has("Notifications") }
            onAllNodesWithText("Notifications").onFirst().performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { has("Heat arrived") }
            onNode(hasText("Heat arrived") and SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus)).performSemanticsAction(SemanticsActions.RequestFocus)
            waitForIdle()
            press(Key.DirectionRight)
            press(Key.DirectionCenter)
            waitUntil(timeoutMillis = UiTimeoutMs) { !has("Heat arrived") }
            assertEquals(listOf("DELETE /n1"), calls.toList())
            mainClock.advanceTimeBy(500)
            onNode(hasText("Dune arrived") and isFocused()).assertExists("the next notification did not take focus")
        }
    }

    private fun DesktopComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(300)
        waitForIdle()
    }

    @Test
    fun `clear read asks first, then leaves only the unread`() = inbox(FormFactor.Desktop) {
        onNodeWithText("Clear read").performClick()
        waitForIdle()
        assertTrue(calls.isEmpty(), "cleared without asking")
        onNodeWithText("Clear").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !has("Dune arrived") && !has("Dark failed") }
        assertEquals(listOf("DELETE /read"), calls.toList())
        assertTrue(has("Heat arrived"))
    }
}
