package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Profile
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.ProfileAvatar
import dev.kobbler.app.ui.components.Edge
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.edgeLine
import dev.kobbler.app.ui.safeBottomPadding

val KobPhoneBottomBarHeight: Dp = 62.dp

@Composable
internal fun KobPhoneBottomBar(
    tabs: List<Destination.Tab>,
    active: Destination.Tab,
    modifier: Modifier = Modifier,
    profile: Profile? = null,
    unread: Int = 0,
    onSearch: () -> Unit = {},
    onSelect: (Destination.Tab) -> Unit = {},
) {
    val colors = KobappTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bg)
            .edgeLine(Edge.Top, colors.lineSoft)
            .safeBottomPadding()
            .height(KobPhoneBottomBarHeight),
    ) {
        tabs.forEach { tab ->
            if (tab == Destination.Tab.Library) {
                BarItem("Search", selected = false, onSearch) { Icon(Lucide.Search, null, tint = it, modifier = Modifier.size(22.dp)) }
            }
            val more = tab == Destination.Tab.More
            BarItem(
                label = tab.title.substringBefore(' '),
                selected = tab == active,
                onClick = { onSelect(tab) },
                description = "$unread unread".takeIf { more && unread > 0 },
            ) { tint ->
                if (more && profile != null) {
                    WithUnreadDot(unread) { ProfileAvatar(profile, size = 24.dp) }
                } else {
                    WithUnreadDot(if (more) unread else 0) { Icon(tab.icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.BarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    description: String? = null,
    icon: @Composable (tint: Color) -> Unit,
) {
    val tint = if (selected) KobappTheme.colors.action else KobappTheme.colors.textLo
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { if (description != null) stateDescription = description },
    ) {
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { icon(tint) }
        Text(label, color = tint, style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}
