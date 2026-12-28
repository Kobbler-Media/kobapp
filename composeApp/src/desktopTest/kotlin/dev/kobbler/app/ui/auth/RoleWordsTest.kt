package dev.kobbler.app.ui.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.dashboard.ProfileScreen
import io.ktor.client.HttpClient
import kotlin.test.Test

/** Roles read in the words web-v2 uses, wherever kobapp shows one. */
@OptIn(ExperimentalTestApi::class)
class RoleWordsTest {

    @Test
    fun `the household list names each person's role`() = signedIn("admin") { auth, _ ->
        runUiTest {
            setContent { KobappTheme { HouseholdProfilesDialog(auth, onDismiss = {}, onAdded = {}) } }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("mum@home", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("mum@home · Manager").assertExists()
            onNodeWithText("kid@home · Kids profile").assertExists()
            onNodeWithText("gran@home · Member").assertExists()
        }
    }

    @Test
    fun `a contributor's profile says Manager, not admin`() = signedIn("contributor") { auth, stub ->
        runUiTest {
            setContent {
                CompositionLocalProvider(LocalAuthState provides auth) {
                    KobappTheme { ProfileScreen(api = KobblerApi(HttpClient(), stub.url, "me"), onBack = {}) }
                }
            }
            waitForIdle()
            onNodeWithText("Manager").assertExists()
            onAllNodesWithText("admin", ignoreCase = true).assertCountEquals(0)
        }
    }
}
