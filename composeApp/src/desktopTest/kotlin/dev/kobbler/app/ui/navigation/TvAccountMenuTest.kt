package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.OptionsModalTag
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A remote reaches the account at the foot of a TV's menu, and its options open in the middle of the screen. */
@OptIn(ExperimentalTestApi::class)
class TvAccountMenuTest {

    private fun tv(test: DesktopComposeUiTest.(NavigationState) -> Unit) = runUiTest(width = 960, height = 540) {
        DataCache.clear()
        StubServer(TabPageStubs.routes).use { stub ->
            val nav = NavigationState()
            setContent {
                val auth = AuthState(rememberCoroutineScope(), FormFactor.TV)
                CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.TV) {
                        DesktopScaffold(nav, defaultNavConfig, KobblerApi(HttpClient(), stub.url, "token"), FormFactor.TV, player = null, gps = GlobalPlayerState())
                    }
                }
            }
            waitForIdle()
            press(Key.Escape)
            repeat(defaultNavConfig.menuTabs.size + 2) { press(Key.DirectionDown) }
            onAllNodes(isRoot())[0].performKeyInput { keyDown(Key.Enter) }
            waitUntil(timeoutMillis = UiTimeoutMs) {
                onAllNodes(isFocused() and hasAnyAncestor(hasTestTag(OptionsModalTag))).fetchSemanticsNodes().size == 1
            }
            // The window the press opened gets the rest of it: what a held key repeats, then its release.
            press(Key.Enter)
            test(nav)
        }
    }

    private fun DesktopComposeUiTest.modals() = onAllNodesWithTag(OptionsModalTag).fetchSemanticsNodes().size

    private fun DesktopComposeUiTest.press(key: Key) {
        val roots = onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().lastIndex].performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(100)
        waitForIdle()
    }

    @Test
    fun `back closes it`() = tv {
        press(Key.Escape)
        waitUntil(timeoutMillis = UiTimeoutMs) { modals() == 0 }
        assertTrue(onAllNodesWithText("kobbler").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `holding OK a moment too long chooses nothing`() = tv { assertEquals(1, modals()) }

    @Test
    fun `its first option is the inbox`() = tv { nav ->
        press(Key.Enter)
        waitUntil(timeoutMillis = UiTimeoutMs) { modals() == 0 }
        assertEquals(Destination.Tab.Activity, nav.current)
    }
}
