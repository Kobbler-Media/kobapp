package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.NotificationDto
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.onHover
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

/**
 * The delete button is a sibling of the clickable body, not a child: a remote's Right only
 * reaches a focus target that lies outside the focused one.
 */
@Composable
internal fun NotificationRow(notification: NotificationDto, onOpen: () -> Unit, onDelete: () -> Unit) {
    var hovered by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .focusKeyGroup("notification.${notification.id}")
            .onHover { hovered = it }
            .background(if (hovered) KobappTheme.colors.elev2 else Color.Transparent, KobappTheme.shapes.card)
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotificationBody(notification, onOpen, Modifier.weight(1f))
        IconBtn(Lucide.X, "Delete ${notification.title}", focusKey = "delete", tint = KobappTheme.colors.textLo, onClick = onDelete)
    }
}

@Composable
private fun NotificationBody(notification: NotificationDto, onOpen: () -> Unit, modifier: Modifier) {
    val colors = KobappTheme.colors
    val unread = !notification.read
    val focus = rememberTvFocusState()
    Row(
        modifier
            .focusKey("body")
            .tvFocusGlow(focus, cornerRadiusDp = 10f, scale = 1.01f)
            .clip(KobappTheme.shapes.card)
            .tvClickable(focus, onOpen)
            .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).background(if (unread) colors.accNotif.copy(alpha = 0.22f) else colors.elev3, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(iconFor(notification.entityType), null, tint = if (unread) colors.accNotif else colors.textMd, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                notification.title,
                style = KobappTheme.type.body.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium),
                color = colors.textHi,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (notification.message.isNotBlank()) {
                Text(notification.message, style = KobappTheme.type.bodySm, color = colors.textLo, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            notification.createdAt?.let(::relativeTime)?.takeIf { it.isNotEmpty() }?.let {
                Text(if (it == "now") "just now" else "$it ago", style = KobappTheme.type.caption, color = colors.textLo)
            }
        }
        if (unread) Box(Modifier.size(9.dp).background(colors.accNotif, CircleShape))
    }
}

private fun iconFor(entityType: String?): ImageVector = when (entityType) {
    "book" -> Lucide.BookOpen
    "movie" -> Lucide.Clapperboard
    else -> if (listOf("episode", "season", "show", "tv").any { it in entityType.orEmpty() }) Lucide.Tv else Lucide.Bell
}
