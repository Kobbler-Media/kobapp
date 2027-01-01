package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.Profile
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.ProfileAvatar
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.navigation.AccountOpens
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.LocalPageCorner
import dev.kobbler.app.ui.navigation.ManagedTabs
import dev.kobbler.app.ui.navigation.SignOutDialog
import dev.kobbler.app.ui.navigation.rememberBusy
import dev.kobbler.app.ui.navigation.roleLabel

/** The web's /more: everything a phone's bar or a TV's menu leaves out. A desktop has the account menu instead. */
@Composable
internal fun MoreScreen(
    api: KobblerApi,
    tabs: List<Destination.Tab>,
    unread: Int,
    opens: AccountOpens,
    modifier: Modifier = Modifier,
) {
    val auth = LocalAuthState.current
    var signingOut by remember { mutableStateOf(false) }
    val yours = tabs - ManagedTabs
    val downloads = Destination.Tab.Downloads in tabs
    // A Kids profile's activity page is its notifications, which have their own row.
    val activity = Destination.Tab.Activity in tabs && !auth.isKids
    val busy = rememberBusy(api, downloads)
    HubPage(modifier) {
        auth.currentProfile?.let { Who(it) }
        SettingsCard {
            SettingsRow(Lucide.Bell, "Notifications", key = "notifications", note = "$unread unread".takeIf { unread > 0 }, opens = true, onClick = opens.notifications)
        }
        if (yours.isNotEmpty()) SettingsGroup("Yours") {
            yours.forEach { tab -> SettingsRow(tab.icon, tab.title, key = tab.title, opens = true) { opens.tab(tab) } }
        }
        if (downloads || activity) SettingsGroup("Manage") {
            if (downloads) {
                SettingsRow(Lucide.Download, "Downloads", key = "downloads", note = busy.downloadsNote, opens = true) { opens.wanted(WantedTab.Downloads) }
                SettingsRow(Lucide.Clock, "Wanted", key = "wanted", opens = true) { opens.wanted(WantedTab.Wanted) }
            }
            if (activity) SettingsRow(Lucide.Activity, "Activity", key = "activity", note = busy.jobsNote, opens = true, onClick = opens.activity)
        }
        SettingsGroup("Account") {
            SettingsRow(Lucide.SlidersHorizontal, "Settings", key = "settings", opens = true) { opens.tab(Destination.Tab.Settings) }
            SettingsRow(Lucide.UserRound, "Your profile", key = "profile", opens = true, onClick = opens.profile)
            if (auth.profiles.size > 1) SettingsRow(Lucide.Users, "Switch profile", key = "switch", opens = true, onClick = auth::showPicker)
            SettingsRow(Lucide.LogOut, "Sign out", key = "sign-out", danger = true) { signingOut = true }
        }
    }
    if (signingOut) SignOutDialog({ signingOut = false; opens.signOut() }) { signingOut = false }
}

@Composable
private fun Who(profile: Profile) = Row(
    Modifier.fillMaxWidth().padding(end = LocalPageCorner.current),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    ProfileAvatar(profile, size = 48.dp)
    Column {
        Text(profile.displayName, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi)
        Text(profile.roleLabel, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
    }
}
