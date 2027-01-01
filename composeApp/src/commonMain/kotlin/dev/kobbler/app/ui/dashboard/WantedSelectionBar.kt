package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedItem
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.kobfocus.focusKey

private class SelectionAction(val key: String, val label: String, val icon: ImageVector, val enabled: Boolean = true, val onClick: () -> Unit)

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
    if (!selecting) {
        KobButton("Select", onClick = onStart, enabled = canSelect, size = KobButtonSize.Small, icon = Lucide.SquareCheck, modifier = Modifier.focusKey("wanted-select", entryEligible = false))
        return
    }
    val acting = chosen.isNotEmpty() && !busy
    val search = SelectionAction("search", "Search now", Lucide.Search, acting) { onAction(WantedAction.Search) }
    val plain = listOf(
        SelectionAction("done", "Done", Lucide.Check, onClick = onDone),
        SelectionAction("select-all", if (allShown) "Select none" else "Select all", if (allShown) Lucide.SquareX else Lucide.SquareCheck) { onToggleAll(allShown) },
    )
    val letGo = listOf(
        SelectionAction("unwant", "Unwant", Lucide.BookmarkMinus, acting) { onAction(WantedAction.Unwant) },
        SelectionAction("cancel", "Cancel downloads", Lucide.X, acting && chosen.any { it.downloading }) { onAction(WantedAction.Cancel) },
    )
    val count = @Composable { Text("${chosen.size} selected", style = KobappTheme.type.label, color = KobappTheme.colors.textLo) }
    val gap = Arrangement.spacedBy(8.dp)
    if (LocalFormFactor.current == FormFactor.Phone) {
        Column(verticalArrangement = gap) {
            count()
            ActionButton(search, Modifier.fillMaxWidth(), KobButtonStyle.Primary)
            Row(horizontalArrangement = gap) {
                // Three to a phone's width: their icons would cut the words short.
                plain.forEach { ActionButton(it, Modifier.weight(1f), icon = null) }
                MoreButton(letGo, Modifier.weight(1f))
            }
        }
    } else {
        FlowRow(horizontalArrangement = gap, verticalArrangement = gap, itemVerticalAlignment = Alignment.CenterVertically) {
            ActionButton(search, style = KobButtonStyle.Primary)
            (plain + letGo).forEach { ActionButton(it) }
            count()
        }
    }
}

@Composable
private fun ActionButton(action: SelectionAction, modifier: Modifier = Modifier, style: KobButtonStyle = KobButtonStyle.Ghost, icon: ImageVector? = action.icon) =
    KobButton(action.label, action.onClick, modifier.focusKey("wanted-${action.key}", entryEligible = action.enabled), style, enabled = action.enabled, icon = icon)

@Composable
private fun MoreButton(actions: List<SelectionAction>, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    Box(modifier, propagateMinConstraints = true) {
        KobButton("More", { open = true }, Modifier.focusKey("wanted-more", focusRequester = anchor), menuOpen = open)
        OptionsMenu(open, "More", anchor, { open = false }) { close ->
            actions.forEach { OptionItem(it.key, it.icon, it.label, enabled = it.enabled, onClick = { close(); it.onClick() }) }
        }
    }
}
