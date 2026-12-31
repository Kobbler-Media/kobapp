package dev.kobbler.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class CardAction(val label: String, val onClick: () -> Unit, val icon: ImageVector)

/** What a held card offers: a long press on touch, OK held down on a remote. [note] heads the list as plain text. */
@Composable
internal fun CardMenu(
    title: String,
    actions: List<CardAction>,
    expanded: Boolean,
    anchor: FocusRequester,
    note: String? = null,
    onClose: () -> Unit,
) {
    if (actions.isEmpty()) return
    OptionsMenu(expanded, title, anchor, onClose) { close ->
        if (note != null) OptionsNote(note)
        actions.forEach { action ->
            OptionItem(
                key = action.label,
                icon = action.icon,
                label = action.label,
                onClick = {
                    close()
                    action.onClick()
                },
            )
        }
    }
}
