package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedItem
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.kobfocus.focusKey

@Composable
internal fun WantedSelectionBar(
    selecting: Boolean,
    chosen: List<WantedItem>,
    allShown: Boolean,
    canSelect: Boolean,
    busy: Boolean,
    onStart: () -> Unit,
    onToggleAll: (allShown: Boolean) -> Unit,
    onAction: (WantedAction) -> Unit,
    onDone: () -> Unit,
) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    if (!selecting) {
        KobButton("Select", onClick = onStart, style = KobButtonStyle.Ghost, enabled = canSelect, modifier = Modifier.focusKey("wanted-select"))
        return
    }
    val acting = chosen.isNotEmpty() && !busy
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dimens.s2),
        verticalArrangement = Arrangement.spacedBy(dimens.s2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${chosen.size} selected", style = KobappTheme.type.label, color = colors.textLo)
        KobButton(if (allShown) "Select none" else "Select all", onClick = { onToggleAll(allShown) }, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("wanted-select-all"))
        KobButton("Search now", onClick = { onAction(WantedAction.Search) }, enabled = acting, modifier = Modifier.focusKey("wanted-search"))
        KobButton("Unwant", onClick = { onAction(WantedAction.Unwant) }, enabled = acting, modifier = Modifier.focusKey("wanted-unwant"))
        KobButton(
            "Cancel downloads",
            onClick = { onAction(WantedAction.Cancel) },
            enabled = acting && chosen.any { it.downloading },
            modifier = Modifier.focusKey("wanted-cancel"),
        )
        KobButton("Done", onClick = onDone, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("wanted-done"))
    }
}
