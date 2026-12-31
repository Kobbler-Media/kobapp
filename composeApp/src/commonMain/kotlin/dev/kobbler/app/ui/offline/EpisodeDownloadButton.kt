package dev.kobbler.app.ui.offline

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.offline.OfflineItem
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.components.IconBtn
import kotlinx.coroutines.launch

/** An episode row's download control: one tap starts it; once there is one, a tap asks what to do with it. */
@Composable
internal fun EpisodeDownloadButton(item: OfflineItem?, accent: Color, onDownload: () -> Unit) {
    val engine = LocalOfflineEngine.current ?: return
    val colors = KobappTheme.colors
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    Box {
        IconBtn(
            icon = when (item?.state) {
                null -> Lucide.HardDriveDownload
                OfflineState.Complete -> Lucide.CircleCheck
                OfflineState.Failed -> Lucide.CircleAlert
                else -> Lucide.Download
            },
            description = item?.let(::stateLabel) ?: "Save episode offline",
            focusKey = "download",
            tint = when (item?.state) {
                null -> colors.textLo
                OfflineState.Complete -> colors.ok
                OfflineState.Failed -> colors.warn
                else -> accent
            },
            onClick = { if (item == null) onDownload() else open = true },
            modifier = Modifier.focusRequester(anchor),
        )
        if (item != null) {
            OptionsMenu(expanded = open, title = item.title, anchor = anchor, onClose = { open = false }) { close ->
                if (item.state == OfflineState.Failed) {
                    OptionItem("retry", Lucide.RefreshCw, "Try again", accent, onClick = { close(); engine.retry(item.key) })
                }
                OptionItem(
                    "remove",
                    if (item.state == OfflineState.Complete) Lucide.Trash2 else Lucide.X,
                    if (item.state == OfflineState.Complete) "Remove from device" else "Cancel saving",
                    accent,
                    onClick = { close(); scope.launch { engine.remove(item.key) } },
                )
            }
        }
    }
}
