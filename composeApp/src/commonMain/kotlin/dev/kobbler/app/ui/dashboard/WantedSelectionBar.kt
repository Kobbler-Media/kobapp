package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedItem
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.detail.DetailActionRow
import dev.kobbler.app.ui.detail.RowAction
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
    val dimens = KobappTheme.dimens
    if (!selecting) {
        KobButton("Select", onClick = onStart, enabled = canSelect, modifier = Modifier.focusKey("wanted-select"))
        return
    }
    val acting = chosen.isNotEmpty() && !busy
    val wide = LocalFormFactor.current != FormFactor.Phone
    val actions = listOf(
        RowAction("wanted-search", "Search now", Lucide.Search, { onAction(WantedAction.Search) }, enabled = acting),
        RowAction("wanted-done", "Done", Lucide.Check, onDone),
        RowAction("wanted-select-all", if (allShown) "Select none" else "Select all", if (allShown) Lucide.SquareX else Lucide.SquareCheck, { onToggleAll(allShown) }),
        RowAction("wanted-unwant", "Unwant", Lucide.BookmarkMinus, { onAction(WantedAction.Unwant) }, enabled = acting),
        RowAction("wanted-cancel", "Cancel downloads", Lucide.X, { onAction(WantedAction.Cancel) }, enabled = acting && chosen.any { it.downloading }),
    )
    val count = @Composable { Text("${chosen.size} selected", style = KobappTheme.type.label, color = KobappTheme.colors.textLo) }
    val row = @Composable { DetailActionRow(actions, KobappTheme.colors.accWanted, wide) }
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.s4), verticalAlignment = Alignment.CenterVertically) {
            count()
            row()
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.s2)) {
            count()
            row()
        }
    }
}
