package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.detail.RowAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class WantState { Idle, Sending, Done, Failed }

@Composable
internal fun rememberWantAction(want: WantAction): RowAction {
    val scope = rememberCoroutineScope()
    var state by remember(want) { mutableStateOf(WantState.Idle) }
    val done = state == WantState.Done
    return RowAction(
        key = "want",
        label = when (state) {
            WantState.Idle -> "Want"
            WantState.Sending -> "Adding…"
            WantState.Done -> "Wanted"
            WantState.Failed -> "Want failed, try again"
        },
        icon = if (done) Lucide.BookmarkFilled else Lucide.Bookmark,
        tint = if (done) KobappTheme.colors.warn else null,
        onClick = {
            if (state == WantState.Idle || state == WantState.Failed) {
                state = WantState.Sending
                scope.launch {
                    state = try {
                        want.run()
                        WantState.Done
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        WantState.Failed
                    }
                }
            }
        },
    )
}
