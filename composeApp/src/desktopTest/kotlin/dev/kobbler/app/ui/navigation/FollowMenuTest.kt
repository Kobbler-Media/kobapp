package dev.kobbler.app.ui.navigation

import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.InMemoryKeyValueStore
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.Profile
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class FollowMenuTest {

    private val before = listOf(MenuEntry("movies"), MenuEntry("books"))
    private val after = listOf(MenuEntry("books"), MenuEntry("movies", hidden = true))

    @Test
    fun `a menu changed on another device arrives here and home is fetched again`() = runUiTest(width = 400, height = 400) {
        val pushed = """{"menu":${Json.encodeToString(after)}}"""
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        StubServer(mapOf("/api/v1/admin/events" to { _ -> "event: menu_changed\ndata: $pushed\n\n" })).use { stub ->
            try {
                val profile = Profile(id = "p", token = "t", apiUrl = stub.url, menu = before)
                val store = InMemoryKeyValueStore().apply {
                    putString("kobbler_profiles_v1", Json.encodeToString(listOf(profile)))
                    putString("kobbler_current_profile_id", profile.id)
                }
                val auth = AuthState(scope, FormFactor.Phone, store)
                val api = KobblerApi(HttpClient(), stub.url, "token")
                DataCache.clear()
                DataCache.put("home", "fetched under the old menu")
                setContent { FollowMenu(auth, api) }
                waitUntil(timeoutMillis = UiTimeoutMs) { auth.menu == after }
                waitForIdle()
                assertFalse(DataCache.isFresh("home"))
            } finally {
                scope.cancel()
            }
        }
    }
}
