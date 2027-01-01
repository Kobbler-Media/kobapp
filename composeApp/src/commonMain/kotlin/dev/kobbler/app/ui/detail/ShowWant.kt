package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.BulkEpisodeAction
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TvShow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How much of a show is being asked for. Held by the page: its row and its Manage tab both change it. */
@Stable
internal class ShowWantState(
    private val showId: String,
    initial: String,
    private val api: KobblerApi,
    private val toast: ToastState,
    private val scope: CoroutineScope,
) {
    var mode by mutableStateOf(initial)
        private set
    var picking by mutableStateOf(false)

    fun pick(next: String) {
        picking = false
        val previous = mode
        mode = next
        scope.launch {
            runCatching { api.setShowAutoWant(showId, next) }
                .onSuccess { toast.show("Wanting ${wantModeLabel(next).lowercase()}") }
                .onFailure {
                    mode = previous
                    toast.show("Could not change what this show wants")
                }
        }
    }

    fun wantMissing() {
        picking = false
        scope.launch {
            runCatching { api.wantAllMissingEpisodes(showId) }
                .onSuccess { toast.show("Wanted every missing episode") }
                .onFailure { toast.show("Could not want the missing episodes") }
        }
    }

    fun unwant(episodeIds: List<String>, wanted: SnapshotStateMap<String, Boolean>) {
        episodeIds.forEach { wanted[it] = false }
        scope.launch {
            runCatching { api.bulkEpisodes(episodeIds, BulkEpisodeAction.Unwant) }
                .onSuccess {
                    if (it.autoWantDisabled) mode = "none"
                    toast.show(bulkDone(BulkEpisodeAction.Unwant, it))
                }
                .onFailure {
                    episodeIds.forEach(wanted::remove)
                    toast.show("Could not remove them from Wanted")
                }
        }
    }
}

@Composable
internal fun rememberShowWant(show: TvShow, api: KobblerApi?, toast: ToastState): ShowWantState? {
    val scope = rememberCoroutineScope()
    if (api == null || !api.canWant) return null
    return remember(show.id, show.autoWantMode, api) { ShowWantState(show.id, show.autoWantMode, api, toast, scope) }
}

@Composable
internal fun ShowWantDialog(want: ShowWantState, accent: Color) {
    if (!want.picking) return
    WantShowDialog(want.mode, accent, onDismiss = { want.picking = false }, onPickMode = want::pick, onWantMissingOnce = want::wantMissing)
}
