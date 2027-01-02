package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.WallPath
import dev.kobbler.app.ui.dashboard.wallOf
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchTileSizeTest {

    private val routes = tvPageRoutes + mapOf(
        WallPath to { _ -> wallOf(*(1..30).map { """{"type":"movie","id":"m$it","title":"Blockbuster $it.","year":2021}""" }.toTypedArray()) },
    )

    private fun DesktopComposeUiTest.tile(title: String): Size {
        val tile = hasText(title, substring = true) and hasClickAction()
        waitUntil(title, UiTimeoutMs) { onAllNodes(tile).fetchSemanticsNodes().isNotEmpty() }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        return onAllNodes(tile).fetchSemanticsNodes().first().boundsInRoot.size
    }

    private fun sizes(formFactor: FormFactor, width: Int, height: Int): Pair<Size, Size> {
        lateinit var sizes: Pair<Size, Size>
        runUiTest(width = width, height = height) {
            DataCache.clear()
            StubServer(routes).use { stub ->
                val nav = NavigationState().apply { navigate(Destination.Tab.Movies) }
                setContent {
                    val scope = rememberCoroutineScope()
                    val auth = remember { AuthState(scope, formFactor) }
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                        KobappTheme(formFactor = formFactor) {
                            val api = remember { KobblerApi(HttpClient(), stub.url, "token", canWant = true, isAdmin = true) }
                            if (formFactor == FormFactor.Phone) MobileScaffold(nav, defaultNavConfig, api, formFactor, null, GlobalPlayerState())
                            else DesktopScaffold(nav, defaultNavConfig, api, formFactor, player = null, gps = GlobalPlayerState())
                        }
                    }
                }
                val browsed = tile("Film 1")
                runOnUiThread {
                    nav.openSearch()
                    nav.searchQuery.setTextAndPlaceCursorAtEnd("block")
                }
                sizes = browsed to tile("Blockbuster 1.")
            }
        }
        return sizes
    }

    @Test
    fun `a title is as big in search as on its own page`() {
        val screens = listOf(
            Triple(FormFactor.TV, 960, 540), Triple(FormFactor.Desktop, 1000, 800), Triple(FormFactor.Desktop, 1600, 900),
            Triple(FormFactor.Phone, 412, 900), Triple(FormFactor.Phone, 800, 1000),
        )
        val seen = screens.associateWith { (formFactor, width, height) -> sizes(formFactor, width, height) }
        assertEquals(seen.mapValues { it.value.first }, seen.mapValues { it.value.second })
    }
}
