package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.player.StreamOutlook
import dev.kobbler.kobfocus.focusKey

internal data class RowAction(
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
    /** Opens the list of streams, from the lead's right edge. */
    val onPickStream: (() -> Unit)? = null,
    val control: (@Composable (lead: Boolean) -> Unit)? = null,
    val menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
)

private const val MostBeside = 2
private const val MostUnder = 3

/**
 * A title's row: the lead, then the [first] of what it can do, as many as there is room for by design
 * rather than by width, and the rest in More. One that would leave More empty is shown whole.
 */
internal fun List<RowAction>.leadThen(wide: Boolean, vararg first: String): List<RowAction> {
    val (standing, others) = drop(1).partition { it.prominent }
    val room = if (wide) MostBeside - standing.size else MostUnder
    if (others.size <= room) return take(1) + standing + others
    val placed = first.mapNotNull { key -> others.find { it.key == key } }.take(room)
    return take(1) + standing + placed + (others - placed.toSet()).map { it.copy(tucked = true) }
}

/** The choice every title's row makes: asking for a title that is not here comes before its trailer. */
internal fun List<RowAction>.inTitleRow(wide: Boolean, hasFile: Boolean): List<RowAction> {
    val first = if (hasFile) listOf("trailer", "watchlist") else listOf("want", "watchlist", "trailer")
    return leadThen(wide, *(first + listOf("download", "downloadShow")).toTypedArray())
}

/** What stands in for Stream until there is one to play. */
internal fun waitingAction(key: String, outlook: StreamOutlook): RowAction? = when (outlook) {
    StreamOutlook.Finding -> RowAction(key, "Finding streams…", Lucide.Play, {}, enabled = false)
    StreamOutlook.None -> RowAction(key, "No streams yet", Lucide.CloudOff, {}, enabled = false)
    StreamOutlook.Ready, StreamOutlook.Failed -> null
}

@Composable
internal fun RowActionControl(action: RowAction, lead: Boolean, fill: Boolean = false) {
    action.control?.let { return it(lead) }
    val focus = Modifier.focusKey(action.key, preferredEntry = lead)
    if (lead) {
        PrimaryAction(
            icon = action.icon,
            label = action.label,
            onClick = action.onClick,
            modifier = focus,
            enabled = action.enabled,
            detail = action.detail,
            remaining = action.remaining,
            fill = fill,
            onPickStream = action.onPickStream,
        )
    } else {
        LabelledAction(
            icon = action.icon,
            label = action.label,
            caption = action.caption,
            onClick = action.onClick,
            modifier = if (fill) focus.fillMaxWidth() else focus,
            tint = action.tint ?: KobappTheme.colors.textHi,
            enabled = action.enabled,
            selected = action.selected,
            prominent = action.prominent,
        )
    }
}

@Composable
internal fun ColumnScope.RowActionMenuEntry(action: RowAction, accent: Color, close: () -> Unit) {
    action.menu?.let { return it(close) }
    OptionItem(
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
