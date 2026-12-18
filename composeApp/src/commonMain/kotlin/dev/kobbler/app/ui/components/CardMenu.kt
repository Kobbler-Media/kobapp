package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.OverflowItem
import dev.kobbler.app.ui.detail.OverflowMenu

@Immutable
data class CardAction(val label: String, val onClick: () -> Unit, val icon: ImageVector? = null)

/** What a held card offers: a long press on touch, OK held down on a remote. [note] heads the list as plain text. */
@Composable
internal fun CardMenu(
    actions: List<CardAction>,
    expanded: Boolean,
    anchor: FocusRequester,
    accent: Color,
    note: String? = null,
    onClose: () -> Unit,
) {
    if (actions.isEmpty()) return
    OverflowMenu(expanded = expanded, anchor = anchor, onClose = onClose) { close ->
        if (note != null) {
            Text(
                note,
                style = KobappTheme.type.caption,
                color = KobappTheme.colors.textLo,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        actions.forEach { action ->
            OverflowItem(
                key = action.label,
                icon = action.icon,
                label = action.label,
                accent = accent,
                onClick = {
                    close()
                    action.onClick()
                },
            )
        }
    }
}
