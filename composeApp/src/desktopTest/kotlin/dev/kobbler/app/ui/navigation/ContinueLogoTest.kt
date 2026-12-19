package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals

/** A continue card raises the player on its title's logo, not on black while the detail page resolves. */
@OptIn(ExperimentalTestApi::class)
class ContinueLogoTest {

    private val pageHeld = CountDownLatch(1)

    private val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        "/api/v1/admin/discover" to { _ ->
            """{"watch_next":[{"media_type":"movie","media_id":"m1","title":"Queued 1","link":"/movies/m1","progress_percent":40,""" +
                """"logo_url":"/api/v1/admin/movies/m1/logo"}],"recently_added":[],"sections":[]}"""
        },
        "/api/v1/admin/dashboard" to { _ -> "{}" },
        "/api/v1/admin/movies/m1" to { _ -> pageHeld.await(); "{}" },
    )

    @Test
    fun `continuing a title raises the player with its logo`() = runUiTest(width = 1280, height = 800) {
        DataCache.clear()
        StubServer(routes).use { stub ->
            val gps = GlobalPlayerState()
            setContent {
                val auth = AuthState(rememberCoroutineScope(), FormFactor.Desktop)
                CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.Desktop) {
                        DesktopScaffold(
                            nav = NavigationState(),
                            navConfig = defaultNavConfig,
                            api = KobblerApi(HttpClient(), stub.url, "token"),
                            formFactor = FormFactor.Desktop,
                            player = null,
                            gps = gps,
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Queued 1").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("upnext-card.0").performClick()
            runOnIdle {
                assertEquals(true, gps.isPreparing)
                assertEquals("${stub.url}/api/v1/admin/movies/m1/logo", gps.logoUrl)
            }
            pageHeld.countDown()
        }
    }
}
