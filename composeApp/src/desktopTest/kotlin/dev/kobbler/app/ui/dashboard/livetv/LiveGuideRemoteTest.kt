package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.UserSettings
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.holdOk
import dev.kobbler.app.ui.dashboard.LiveTvTabKey
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The guide under a remote, inside the app's own frame: that is what hands arrows out. */
@OptIn(ExperimentalTestApi::class)
class LiveGuideRemoteTest {

    private fun remote(body: DesktopComposeUiTest.() -> Unit) = runUiTest(width = 1280, height = 720) {
        DataCache.clear()
        UserSettings.remove(LiveTvTabKey)
        UserSettings.remove(LastLiveChannelKey)
        StubServer(LiveTvStub.routes + ("/api/v1/admin/dashboard" to { _ -> "{}" })).use { stub ->
            val nav = NavigationState().apply { navigate(Destination.Tab.LiveTv) }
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
            waitUntil("the remote is on the first channel", UiTimeoutMs) { remoteOn()?.first == "Seven" }
            waitFor("The Block")
            settle()
            body()
        }
    }

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun DesktopComposeUiTest.press(key: Key) {
        onAllNodes(isRoot()).onLast().performKeyInput { pressKey(key) }
        settle()
    }

    @Test
    fun `left and right step through a channel, up and down keep the time`() = remote {
        assertEquals("Seven" to "Morning News", remoteOn())
        press(Key.DirectionRight)
        assertEquals("Seven" to "Midday Movie", remoteOn())
        press(Key.DirectionDown)
        assertEquals("Nine" to "Kids Show", remoteOn())
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertEquals("Shorts" to "Long Kids", remoteOn())
        press(Key.DirectionDown)
        assertEquals("Silent" to NoListings, remoteOn())
    }

    @Test
    fun `the favourites are one press above the first channel`() = remote {
        press(Key.DirectionUp)
        assertEquals("Favs", remoteOn()?.first)
        press(Key.DirectionDown)
        assertEquals("Seven", remoteOn()?.first)
    }

    @Test
    fun `left from what is on goes to the rail, and right comes back to the channel`() = remote {
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        press(Key.DirectionLeft)
        assertEquals("Nine" to "Kids Show", remoteOn())
        press(Key.DirectionLeft)
        assertNotEquals("Nine", remoteOn()?.first)
        press(Key.DirectionRight)
        assertEquals("Nine", remoteOn()?.first)
    }

    @Test
    fun `ok on a later programme opens it, and back returns to where the remote was`() = remote {
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        assertTrue(has("Record"))
        press(Key.Escape)
        assertTrue(!has("Record"))
        assertEquals("Seven" to "Midday Movie", remoteOn())
    }

    @Test
    fun `holding ok on what is on opens it instead of playing`() = remote {
        holdOk(onNode(isFocused() and hasContentDescription("Seven")))
        settle()
        assertTrue(has("Watch") && has("Record"), "the programme did not open")
        assertEquals(1, onAllNodes(isDialog()).fetchSemanticsNodes().size)
    }
}
