package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.Profile
import dev.kobbler.app.theme.ButtonWeight
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ConfirmDialog
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.OptionsDivider
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.dashboard.WantedTab

/** Where the account menu leads. */
internal class AccountOpens(
    val tab: (Destination.Tab) -> Unit,
    val notifications: () -> Unit,
    val activity: () -> Unit,
    val wanted: (WantedTab) -> Unit,
    val profile: () -> Unit,
    val signOut: () -> Unit,
)

internal val Profile.roleLabel: String
    get() = when {
        isKids -> "Kids profile"
        role == "admin" -> "Admin"
        role == "contributor" -> "Manager"
        else -> "Member"
    }

/** What the web keeps under the avatar: the inbox, what needs managing, and the person's own pages. */
@Composable
internal fun AccountMenu(
    expanded: Boolean,
    anchor: FocusRequester,
    api: KobblerApi,
    unread: Int,
    tabs: List<Destination.Tab>,
    opens: AccountOpens,
    onDismiss: () -> Unit,
) {
    val auth = LocalAuthState.current
    val profile = auth.currentProfile
    var signingOut by remember { mutableStateOf(false) }
    OptionsMenu(expanded, "Account", anchor, onDismiss) { close ->
        // The page a choice opens takes focus itself; only a closed menu hands it back.
        fun opening(open: () -> Unit) = { onDismiss(); open() }
        if (profile != null) {
            Who(profile)
            OptionsDivider()
        }
        OptionItem("notifications", Lucide.Bell, "Notifications", onClick = opening(opens.notifications), trailing = note("$unread".takeIf { unread > 0 }))
        OptionsDivider()
        val downloads = Destination.Tab.Downloads in tabs
        val activity = Destination.Tab.Activity in tabs && !auth.isKids
        val busy = rememberBusy(api, downloads)
        if (downloads || activity) {
            GroupLabel("Manage")
            if (downloads) {
                OptionItem("downloads", Lucide.Download, "Downloads", onClick = opening { opens.wanted(WantedTab.Downloads) }, trailing = note(busy.downloadsNote))
                OptionItem("wanted", Lucide.Clock, "Wanted", onClick = opening { opens.wanted(WantedTab.Wanted) })
            }
            if (activity) OptionItem("activity", Lucide.Activity, "Activity", onClick = opening(opens.activity), trailing = note(busy.jobsNote))
            OptionsDivider()
        }
        OptionItem("settings", Lucide.SlidersHorizontal, "Settings", onClick = opening { opens.tab(Destination.Tab.Settings) })
        OptionItem("profile", Lucide.UserRound, "Your profile", onClick = opening(opens.profile))
        if (auth.profiles.size > 1) OptionItem("switch", Lucide.Users, "Switch profile", onClick = opening(auth::showPicker))
        OptionItem("sign-out", Lucide.LogOut, "Sign out", onClick = { close(); signingOut = true })
    }
    if (signingOut) SignOutDialog({ signingOut = false; opens.signOut() }) { signingOut = false }
}

private fun note(text: String?): (@Composable () -> Unit)? = text?.let { { NoteBadge(it) } }

@Composable
internal fun SignOutDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = "Sign out?",
    body = "You'll need to sign in to your kobbler server again on this device.",
    confirmLabel = "Sign out",
    danger = true,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
private fun Who(profile: Profile) = Row(
    Modifier.width(308.dp).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    AccountAvatar(profile, 44.dp)
    Column {
        Text(profile.displayName, style = KobappTheme.type.body.copy(fontWeight = ButtonWeight), color = KobappTheme.colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(profile.roleLabel, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
    }
}

@Composable
private fun ColumnScope.GroupLabel(text: String) = Text(
    text,
    style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
    color = KobappTheme.colors.textLo,
    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
)

