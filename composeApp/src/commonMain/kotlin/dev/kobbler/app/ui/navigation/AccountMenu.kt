package dev.kobbler.app.ui.navigation

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide

@Composable
internal fun AccountMenu(expanded: Boolean, unread: Int, onDismiss: () -> Unit, onOpen: (Destination) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = KobappTheme.colors.elev2) {
        AccountItem("Notifications", Lucide.Bell, note = unread.takeIf { it > 0 }?.toString()) { onOpen(Destination.Tab.Activity) }
        AccountItem("Your profile", Lucide.UserRound) { onOpen(Destination.Profile) }
        AccountItem("Settings", Lucide.Settings) { onOpen(Destination.Tab.Settings) }
    }
}

@Composable
private fun AccountItem(label: String, icon: ImageVector, note: String? = null, onClick: () -> Unit) {
    val colors = KobappTheme.colors
    DropdownMenuItem(
        text = { Text(label, style = KobappTheme.type.body, color = colors.textHi) },
        leadingIcon = { Icon(icon, null, tint = colors.textMd) },
        trailingIcon = note?.let { { Text(it, style = KobappTheme.type.bodySm, color = colors.action) } },
        onClick = onClick,
    )
}
