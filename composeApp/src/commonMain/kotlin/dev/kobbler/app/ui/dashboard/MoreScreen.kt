package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.ProfileAvatar
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.LocalPageCorner

private val Managing = setOf(Destination.Tab.Downloads, Destination.Tab.Activity)

/** A phone's way to everything that is neither on its bottom bar nor in the library. */
@Composable
internal fun MoreScreen(
    tabs: List<Destination.Tab>,
    unread: Int,
    onOpen: (Destination.Tab) -> Unit,
    onOpenActivity: (ActivityTab) -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val auth = LocalAuthState.current
    val profile = auth.currentProfile
    // A Kids profile's activity page is its notifications, which have their own row.
    val (managing, yours) = tabs.filterNot { auth.isKids && it == Destination.Tab.Activity }.partition { it in Managing }
    HubPage(modifier) {
        if (profile != null) {
            Row(
                Modifier.fillMaxWidth().padding(end = LocalPageCorner.current).clickable(onClick = onOpenProfile),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatar(profile, size = 48.dp)
                Column {
                    Text(profile.displayName, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi)
                    profile.email?.let { Text(it, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo) }
                }
            }
        }
        SettingsCard {
            SettingsRow(Lucide.Bell, "Notifications", key = "notifications", value = "$unread unread".takeIf { unread > 0 }, opens = true) {
                onOpenActivity(ActivityTab.Notifications)
            }
        }
        TabGroup("Yours", yours, onOpen)
        TabGroup("Manage", managing) { if (it == Destination.Tab.Activity) onOpenActivity(ActivityTab.History) else onOpen(it) }
        SettingsGroup("Account") {
            SettingsRow(Lucide.UserRound, "Your profile", key = "profile", opens = true, onClick = onOpenProfile)
            SettingsRow(Lucide.Settings, "Settings", key = "settings", opens = true) { onOpen(Destination.Tab.Settings) }
        }
    }
}

@Composable
private fun TabGroup(label: String, tabs: List<Destination.Tab>, onOpen: (Destination.Tab) -> Unit) {
    if (tabs.isEmpty()) return
    SettingsGroup(label) {
        tabs.forEach { tab -> SettingsRow(tab.icon, tab.title, key = tab.title, opens = true) { onOpen(tab) } }
    }
}
