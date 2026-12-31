package dev.kobbler.app.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.OptionsMenu

@Composable
internal fun AccountMenu(expanded: Boolean, unread: Int, onDismiss: () -> Unit, onOpen: (Destination) -> Unit) {
    val anchor = remember { FocusRequester() }
    OptionsMenu(expanded, "Account", anchor, onDismiss) {
        OptionItem(
            "notifications", Lucide.Bell, "Notifications", onClick = { onOpen(Destination.Tab.Activity) },
            trailing = { if (unread > 0) Text("$unread", style = KobappTheme.type.bodySm, color = KobappTheme.colors.action) },
        )
        OptionItem("profile", Lucide.UserRound, "Your profile", onClick = { onOpen(Destination.Profile) })
        OptionItem("settings", Lucide.Settings, "Settings", onClick = { onOpen(Destination.Tab.Settings) })
    }
}
