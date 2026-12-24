package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.STREAM_CONNECTED
import dev.kobbler.app.ui.components.DataCache
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val MenuJson = Json { ignoreUnknownKeys = true }

/** Keeps the menu as the server has it, and drops what was fetched under the old one. */
@Composable
internal fun FollowMenu(auth: AuthState, api: KobblerApi) {
    LaunchedEffect(api) {
        launch {
            api.libraryEvents().filter { it.kind == "menu_changed" }.collect { frame ->
                val menu = frame.data["menu"] ?: return@collect
                runCatching { MenuJson.decodeFromJsonElement(ListSerializer(MenuEntry.serializer()), menu) }
                    .onSuccess(auth::applyMenu)
            }
        }
        // The first connection follows a sign-in that has just asked.
        api.libraryEvents().filter { it.kind == STREAM_CONNECTED }.drop(1).collect { auth.refreshCurrentProfile() }
    }
    val shown = auth.menu.filterNot { it.hidden }.mapTo(mutableSetOf()) { it.id }
    val fetchedUnder = remember(api) { mutableSetOf<String>().apply { addAll(shown) } }
    LaunchedEffect(shown) {
        if (fetchedUnder == shown) return@LaunchedEffect
        fetchedUnder.clear()
        fetchedUnder += shown
        DataCache.invalidate("home", "dashboard")
    }
}
