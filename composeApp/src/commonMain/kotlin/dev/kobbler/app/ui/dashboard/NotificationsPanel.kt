package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.ListSkeleton
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.SegmentedFilter
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.kobfocus.FocusScope
import dev.kobbler.kobfocus.LocalFocusScope

internal const val NotificationsPanelTag = "notifications-panel"

/** The inbox beside a desktop window's avatar, as on the web. Everywhere else it is a page, [NotificationsScreen]. */
@Composable
internal fun NotificationsPanel(api: KobblerApi, onOpenLink: (String) -> Unit, onRead: () -> Unit, onClose: () -> Unit) {
    val colors = KobappTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val below = with(LocalDensity.current) { 52.dp.roundToPx() }
    // Its own memory: the page's must still name what was focused before this opened.
    val focusScope = remember { FocusScope() }
    Popup(Alignment.TopEnd, IntOffset(0, below), onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        CompositionLocalProvider(LocalFocusScope provides focusScope) {
            Column(
                Modifier
                    .testTag(NotificationsPanelTag)
                    .padding(bottom = 24.dp)
                    .width(420.dp)
                    .heightIn(max = 640.dp)
                    .shadow(16.dp, shape)
                    .background(colors.elev1, shape)
                    .border(1.dp, colors.line, shape),
            ) {
                PanelContent(api, onOpenLink, onRead, onClose)
            }
        }
    }
}

@Composable
private fun PanelContent(api: KobblerApi, onOpenLink: (String) -> Unit, onRead: () -> Unit, onClose: () -> Unit) {
    val colors = KobappTheme.colors
    val (state, retry) = rememberCached("notifications") { api.getNotifications() }
    var unreadOnly by remember { mutableStateOf(false) }
    AsyncContent(state, skeleton = { ListSkeleton() }, onRetry = retry) { data ->
        val inbox = rememberInbox(data.notifications, api, onRead)
        Column {
            Row(Modifier.height(56.dp).padding(start = 18.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", style = KobappTheme.type.h3.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = colors.textHi, modifier = Modifier.weight(1f))
                KobButton("Mark all read", inbox::readAll, style = KobButtonStyle.Bare, size = KobButtonSize.Small, enabled = inbox.unread > 0)
                IconBtn(Lucide.X, "Close", focusKey = "close", tint = colors.textMd, onClick = onClose)
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SegmentedFilter(listOf("All", "Unread"), if (unreadOnly) 1 else 0) { unreadOnly = it == 1 }
                if (inbox.anyRead && !unreadOnly) ClearReadButton(inbox)
            }
            val shown = if (unreadOnly) inbox.items.filterNot { it.read } else inbox.items
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp)) {
                    Text(
                        if (unreadOnly) "You're all caught up." else "Nothing yet. Arrivals and finished downloads show up here.",
                        style = KobappTheme.type.bodySm,
                        color = colors.textLo,
                    )
                }
            }
            LazyColumn(contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                items(shown, key = { it.id }) { one ->
                    NotificationRow(one, onOpen = { inbox.read(one); one.entityUrl?.let(onOpenLink) }, onDelete = { inbox.remove(one) })
                }
            }
        }
    }
}

/** Asks once more in place: a dialog over a popup would close it. */
@Composable
private fun ClearReadButton(inbox: Inbox) {
    var sure by remember { mutableStateOf(false) }
    KobButton(
        if (sure) "Remove all read ones?" else "Clear read",
        onClick = {
            if (sure) inbox.clearRead()
            sure = !sure
        },
        style = if (sure) KobButtonStyle.Danger else KobButtonStyle.Bare,
        size = KobButtonSize.Small,
    )
}
