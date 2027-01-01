package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.ListSkeleton
import dev.kobbler.app.ui.PinnedHeader
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.*

@Composable
fun NotificationsScreen(
    api: KobblerApi,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    tabSwitch: (@Composable () -> Unit)? = null,
    onOpenLink: (String) -> Unit = {},
) {
    val (state, retry) = rememberCached("notifications") { api.getNotifications() }
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val compact = formFactor == FormFactor.Phone
    val accent = colors.accNotif
    val gutter = when (formFactor) {
        FormFactor.TV -> dimens.pageGutterTv
        FormFactor.Phone -> dimens.pageGutterPhone
        else -> dimens.pageGutter
    }

    AsyncContent(state, skeleton = { ListSkeleton() }, onRetry = retry, modifier = modifier) { data ->
        val inbox = rememberInbox(data.notifications, api, onRead = {})
        var confirmClear by remember { mutableStateOf(false) }
        val unreadCount = inbox.unread

        // The header stays when the inbox is empty: it carries the switch back to Activity.
        PinnedHeader(
            header = {
                Box(Modifier.padding(horizontal = gutter, vertical = dimens.s4)) {
                    BrowseHeader(
                        title = "Notifications",
                        accent = accent,
                        countLine = if (unreadCount > 0) "$unreadCount unread" else "all caught up",
                        compact = compact,
                        trailing = tabSwitch,
                        secondaryRow = if (inbox.items.isEmpty()) null else {{
                            Row(horizontalArrangement = Arrangement.spacedBy(dimens.s3), verticalAlignment = Alignment.CenterVertically) {
                                if (unreadCount > 0) {
                                    KobButton(
                                        text = "Mark all read",
                                        icon = Lucide.CheckCheck,
                                        size = KobButtonSize.Small,
                                        onClick = inbox::readAll,
                                        modifier = Modifier.focusKey("mark-all-read", entryEligible = false),
                                    )
                                }
                                if (inbox.anyRead) {
                                    KobButton(
                                        text = "Clear read",
                                        icon = Lucide.Trash2,
                                        size = KobButtonSize.Small,
                                        onClick = { confirmClear = true },
                                        modifier = Modifier.focusKey("clear-read", entryEligible = false),
                                    )
                                }
                            }
                        }},
                    )
                }
            },
            modifier = Modifier.fillMaxSize().focusKeyGroup("inbox"),
        ) {
            if (inbox.items.isEmpty()) {
                EmptyState(
                    icon = Lucide.Bell,
                    title = "No notifications",
                    subtitle = "You're all caught up",
                )
            } else {
                val listState = rememberLazyListState()
                FocusEdgeSlack {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = gutter, end = gutter, top = dimens.s2 + LocalTopChromeOverlap.current, bottom = dimens.s6),
                        verticalArrangement = Arrangement.spacedBy(dimens.s1),
                        modifier = Modifier.scrollsUnderTopChrome(listState).fillMaxSize(),
                    ) {
                        items(inbox.items, key = { it.id }) { one ->
                            NotificationRow(one, onOpen = { inbox.read(one); one.entityUrl?.let(onOpenLink) }, onDelete = { inbox.remove(one) })
                        }
                    }
                }
            }
        }

        if (confirmClear) {
            ConfirmDialog(
                title = "Clear read notifications?",
                body = "Every notification you have read is deleted. Unread ones stay.",
                confirmLabel = "Clear",
                danger = true,
                onConfirm = {
                    confirmClear = false
                    inbox.clearRead()
                },
                onDismiss = { confirmClear = false },
            )
        }
    }
}
