package dev.kobbler.app.ui.detail

import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionsMenu
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.player.KeepAction
import dev.kobbler.kobfocus.focusKey

/**
 * The "everything else" control at the end of an action row.
 *
 * [content] receives a close callback; an item that starts work is responsible for
 * dismissing the menu itself, so a slow request does not hold it open.
 */
@Composable
internal fun OverflowActions(
    accent: Color,
    modifier: Modifier = Modifier,
    title: String = "More",
    label: String = "More",
    icon: ImageVector = Lucide.Ellipsis,
    focusKeyName: String = "action.more",
    quiet: Boolean = false,
    labelled: Boolean = false,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    Box(modifier) {
        val anchored = Modifier.focusKey(focusKeyName).focusRequester(anchor)
        if (labelled) {
            LabelledAction(icon = icon, label = label, onClick = { open = true }, accent = accent, modifier = anchored)
        } else {
            IconAction(
                icon = icon,
                label = label,
                onClick = { open = true },
                accent = accent,
                modifier = anchored,
                style = if (quiet) KobButtonStyle.Bare else KobButtonStyle.Ghost,
                captioned = !quiet,
            )
        }
        OptionsMenu(open, title, anchor, onClose = { open = false }, content = content)
    }
}

/**
 * Optimistic: the server round trip is not worth a spinner on a control whose entire
 * value is feeling instant. A failure reverts and says so. [scope] belongs to the page,
 * not the menu: the menu is disposed as it closes, and the request with it.
 */
internal fun watchlistAction(
    inList: Boolean,
    toast: ToastState,
    scope: CoroutineScope,
    onChanged: (Boolean) -> Unit,
    toggle: suspend (Boolean) -> Unit,
) = RowAction(
    key = "watchlist",
    icon = if (inList) Lucide.Check else Lucide.Plus,
    label = "Watchlist",
    selected = inList,
    onClick = {
        val next = !inList
        onChanged(next)
        scope.launch {
            runCatching { toggle(next) }
                .onSuccess { toast.show(if (next) "Added to your watchlist" else "Removed from your watchlist") }
                .onFailure {
                    onChanged(!next)
                    toast.show("Could not update your watchlist")
                }
        }
    },
)

internal fun keepAction(keep: KeepAction) =
    RowAction(key = "keep", icon = Lucide.BookmarkPlus, label = keep.label, enabled = keep.enabled, onClick = keep.run)
