package dev.kobbler.app.ui.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthScreen
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.InMemoryKeyValueStore
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.Profile
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.dashboard.ProfileScreen
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** Roles read in the words web-v2 uses, wherever kobapp shows one. */
@OptIn(ExperimentalTestApi::class)
class RoleWordsTest {

    private fun signedIn(role: String, test: (AuthState, StubServer) -> Unit) {
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/me" to { _ -> """{"user_id":"me","email":"me@home","role":"$role","display_name":"Me"}""" },
            "/api/v1/admin/users" to { _ ->
                """[{"id":"mum","email":"mum@home","role":"contributor"},{"id":"kid","email":"kid@home","role":"viewer","is_kids":true},
                   {"id":"gran","email":"gran@home","role":"viewer"}]"""
            },
            "/api/v1/admin/sessions/refresh" to { _ -> "{}" },
        )
        StubServer(routes).use { stub ->
            val store = InMemoryKeyValueStore().apply {
                putString("kobbler_profiles_v1", Json.encodeToString(listOf(Profile(id = "me", userId = "me", token = "me", apiUrl = stub.url, role = role))))
                putString("kobbler_current_profile_id", "me")
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val auth = AuthState(scope, FormFactor.Desktop, store)
                runBlocking { withTimeout(5.seconds) { while (auth.screen == AuthScreen.Loading) delay(5) } }
                test(auth, stub)
            } finally {
                scope.cancel()
            }
        }
    }

    @Test
    fun `the household list names each person's role`() = signedIn("admin") { auth, _ ->
        runUiTest {
            setContent { KobappTheme { HouseholdProfilesDialog(auth, onDismiss = {}, onAdded = {}) } }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("mum@home", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("mum@home · Contributor").assertExists()
            onNodeWithText("kid@home · Kids profile").assertExists()
            onNodeWithText("gran@home · Member").assertExists()
        }
    }

    @Test
    fun `a contributor's profile says Contributor, not admin`() = signedIn("contributor") { auth, stub ->
        runUiTest {
            setContent {
                CompositionLocalProvider(LocalAuthState provides auth) {
                    KobappTheme { ProfileScreen(api = KobblerApi(HttpClient(), stub.url, "me"), onBack = {}) }
                }
            }
            waitForIdle()
            onNodeWithText("Contributor").assertExists()
            onAllNodesWithText("admin", ignoreCase = true).assertCountEquals(0)
        }
    }
}
