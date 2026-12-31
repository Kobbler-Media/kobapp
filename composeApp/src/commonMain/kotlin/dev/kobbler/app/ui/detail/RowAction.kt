package dev.kobbler.app.ui.detail

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PlayArrow
import dev.kobbler.app.ui.player.StreamOutlook
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKey

internal class RowAction(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val detail: String? = null,
    val progress: Float? = null,
    val remaining: String? = null,
    val tint: Color? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    /** Highlighted beside a lead that has nothing to do. */
    val prominent: Boolean = false,
    /** Kept in More however much room there is. */
    val tucked: Boolean = false,
    /** What it is called where a phone stands it under its icon. */
    val caption: String = label,
    val control: (@Composable (lead: Boolean) -> Unit)? = null,
    val menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
)

/** What stands in for Stream until there is one to play. */
internal fun waitingAction(key: String, outlook: StreamOutlook): RowAction? = when (outlook) {
    StreamOutlook.Finding -> RowAction(key, "Finding streams…", Icons.Outlined.PlayArrow, {}, enabled = false)
    StreamOutlook.None -> RowAction(key, "No streams yet", Icons.Outlined.CloudOff, {}, enabled = false)
    StreamOutlook.Ready, StreamOutlook.Failed -> null
}

internal fun streamsAction(tucked: Boolean = false, onPick: () -> Unit) =
    RowAction("streams", "Streams", Icons.AutoMirrored.Outlined.PlaylistPlay, onPick, tucked = tucked)

@Composable
internal fun RowActionControl(action: RowAction, lead: Boolean, accent: Color, fill: Modifier = Modifier) {
    action.control?.let { return it(lead) }
    val focus = Modifier.focusKey(action.key, preferredEntry = lead)
    if (lead) {
        PrimaryAction(
            icon = action.icon,
            label = action.label,
            onClick = action.onClick,
            modifier = focus.then(fill),
            enabled = action.enabled,
            detail = action.detail,
            progress = action.progress,
            remaining = action.remaining,
        )
    } else {
        LabelledAction(
            icon = action.icon,
            label = action.label,
            caption = action.caption,
            onClick = action.onClick,
            accent = accent,
            modifier = focus.then(fill),
            tint = action.tint ?: if (action.selected) accent else KobappTheme.colors.textHi,
            enabled = action.enabled,
            selected = action.selected,
            prominent = action.prominent,
        )
    }
}

@Composable
internal fun ColumnScope.RowActionMenuEntry(action: RowAction, accent: Color, close: () -> Unit) {
    action.menu?.let { return it(close) }
    OverflowItem(
        key = action.key,
        icon = action.icon,
        label = listOfNotNull(action.label, action.detail).joinToString(" "),
        accent = accent,
        enabled = action.enabled,
        selected = action.selected,
        onClick = {
            close()
            action.onClick()
        },
    )
}
