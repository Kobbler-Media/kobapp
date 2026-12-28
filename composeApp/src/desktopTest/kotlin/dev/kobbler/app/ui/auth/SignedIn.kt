package dev.kobbler.app.ui.auth

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.AuthScreen
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.InMemoryKeyValueStore
import dev.kobbler.app.data.Profile
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.player.StubServer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

/** An [AuthState] signed in as "me", with three more people on its server. */
internal fun signedIn(
    role: String,
    extraRoutes: Map<String, (HttpExchange) -> String> = emptyMap(),
    codes: Map<String, Int> = emptyMap(),
    test: (AuthState, StubServer) -> Unit,
) {
    val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/me" to { _ -> """{"user_id":"me","email":"me@home","role":"$role","display_name":"Me"}""" },
        "/api/v1/admin/users" to { _ ->
            """[{"id":"mum","email":"mum@home","role":"contributor"},{"id":"kid","email":"kid@home","role":"viewer","is_kids":true},
               {"id":"gran","email":"gran@home","role":"viewer"}]"""
        },
        "/api/v1/admin/sessions/refresh" to { _ -> "{}" },
    )
    StubServer(routes + extraRoutes, codes).use { stub ->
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
