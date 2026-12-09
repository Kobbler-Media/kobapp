package dev.kobbler.app.data

import dev.kobbler.app.platform.FormFactor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class LaunchProfileStartTest {
    // Port 1 refuses at once, so the launch-time server refresh fails like being offline.
    private val alice = Profile(id = "alice", token = "t", apiUrl = "http://127.0.0.1:1")
    private val bob = Profile(id = "bob", token = "t", apiUrl = "http://127.0.0.1:1")

    private data class Case(
        val name: String,
        val profiles: List<Profile>,
        val pickerOnLaunch: Boolean,
        val launchFor: String?,
        val screen: AuthScreen,
        val current: String,
    )

    private val cases = listOf(
        Case("link into the last profile, picker on", listOf(alice, bob), true, "alice", AuthScreen.LoggedIn, "alice"),
        Case("link into another profile", listOf(alice, bob), false, "bob", AuthScreen.LoggedIn, "bob"),
        Case("link into a pin-locked profile", listOf(alice, bob.copy(hasPin = true)), false, "bob", AuthScreen.LoggedIn, "alice"),
        Case("link into an unknown profile", listOf(alice, bob), true, "carol", AuthScreen.Picker, "alice"),
        Case("no link", listOf(alice, bob), true, null, AuthScreen.Picker, "alice"),
    )

    @Test
    fun aWatchNextLinkStartsStraightInItsProfile() {
        for (c in cases) runBlocking {
            val store = InMemoryKeyValueStore().apply {
                putString("kobbler_profiles_v1", Json.encodeToString(c.profiles))
                putString("kobbler_current_profile_id", "alice")
                putString("kobbler_show_picker_on_launch", c.pickerOnLaunch.toString())
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val auth = AuthState(scope, FormFactor.TV, store, hosted = null, launchProfileId = { c.launchFor })
                withTimeout(5.seconds) { while (auth.screen == AuthScreen.Loading) delay(5) }
                assertEquals(c.screen to c.current, auth.screen to auth.currentProfileId, c.name)
            } finally {
                scope.cancel()
            }
        }
    }
}
