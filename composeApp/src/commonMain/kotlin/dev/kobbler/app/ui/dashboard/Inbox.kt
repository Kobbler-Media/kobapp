package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.NotificationDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The notifications on screen, and what can be done with them. */
@Stable
internal class Inbox(initial: List<NotificationDto>, private val api: KobblerApi, private val scope: CoroutineScope, private val onRead: () -> Unit) {
    var items by mutableStateOf(initial)
        private set
    val unread: Int get() = items.count { !it.read }
    val anyRead: Boolean get() = items.any { it.read }

    fun read(one: NotificationDto) {
        if (one.read) return
        items = items.map { if (it.id == one.id) it.copy(read = true) else it }
        attempt { api.markNotificationRead(one.id); onRead() }
    }

    fun readAll() = attempt {
        api.markAllNotificationsRead()
        items = items.map { it.copy(read = true) }
        onRead()
    }

    fun remove(one: NotificationDto) = attempt {
        api.deleteNotification(one.id)
        items = items.filterNot { it.id == one.id }
        if (!one.read) onRead()
    }

    fun clearRead() = attempt {
        api.clearReadNotifications()
        items = items.filterNot { it.read }
    }

    private fun attempt(call: suspend () -> Unit) {
        scope.launch {
            try {
                call()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
}

@Composable
internal fun rememberInbox(loaded: List<NotificationDto>, api: KobblerApi, onRead: () -> Unit): Inbox {
    val scope = rememberCoroutineScope()
    val read by rememberUpdatedState(onRead)
    return remember(loaded, api) { Inbox(loaded, api, scope) { read() } }
}
