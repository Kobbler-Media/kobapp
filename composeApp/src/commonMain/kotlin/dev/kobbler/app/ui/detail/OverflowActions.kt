package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonIcon
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.components.height
import dev.kobbler.app.ui.player.KeepAction
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The "everything else" control at the end of an action row: [round] beside named buttons, captioned
 * like the others under a phone's lead.
 *
 * [content] receives a close callback; an item that starts work is responsible for
 * dismissing the menu itself, so a slow request does not hold it open.
 */
@Composable
internal fun OverflowActions(round: Boolean, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    val anchored = Modifier.focusKey("action.more").focusRequester(anchor)
    Box {
        if (round) {
            KobButton(
                onClick = { open = true },
                size = KobButtonSize.Round,
                menuOpen = open,
                modifier = anchored.size(KobButtonSize.Big.height).semantics { contentDescription = MoreLabel },
            ) {
                KobButtonIcon(Lucide.Ellipsis, KobButtonSize.Round)
            }
        } else {
            LabelledAction(Lucide.Ellipsis, MoreLabel, onClick = { open = true }, modifier = anchored, menuOpen = open)
        }
        OptionsMenu(open, MoreLabel, anchor, onClose = { open = false }, content = content)
    }
}

private const val MoreLabel = "More"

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
