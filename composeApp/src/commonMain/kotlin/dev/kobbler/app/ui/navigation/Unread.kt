package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.RefreshOnEvents
import kotlinx.coroutines.CancellationException

/** Keeps the count of unread notifications current: on arrival of one, and on every change of tab, since the inbox is where they get read. */
@Composable
internal fun FollowUnread(nav: NavigationState, api: KobblerApi) {
    var arrivals by remember { mutableIntStateOf(0) }
    LaunchedEffect(api, nav.currentTab, nav.unreadCounts, arrivals) {
        try {
            nav.unread = api.getUnreadNotificationCount()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
    RefreshOnEvents(api, key = api, matches = { it.kind == "notification_created" }, onRefresh = { arrivals++ })
}

@Composable
internal fun WithUnreadDot(unread: Int, content: @Composable () -> Unit) {
    val colors = KobappTheme.colors
    Box {
        content()
        if (unread > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-2).dp)
                    .size(11.dp)
                    .background(colors.action, CircleShape)
                    .border(2.dp, colors.bg, CircleShape),
            )
        }
    }
}
