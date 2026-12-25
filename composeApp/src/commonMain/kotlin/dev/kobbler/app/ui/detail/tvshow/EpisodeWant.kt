package dev.kobbler.app.ui.detail.tvshow

import dev.kobbler.app.data.BulkEpisodeAction
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.detail.ToastState
import dev.kobbler.app.ui.detail.bulkDone

/** Un-wanting goes through the bulk call, which also stops the show wanting the episode straight back. */
internal suspend fun KobblerApi.setEpisodeWanted(id: String, want: Boolean, toast: ToastState?) {
    if (want) return wantEpisode(id)
    val result = bulkEpisodes(listOf(id), BulkEpisodeAction.Unwant)
    if (result.autoWantDisabled) toast?.show(bulkDone(BulkEpisodeAction.Unwant, result))
}
