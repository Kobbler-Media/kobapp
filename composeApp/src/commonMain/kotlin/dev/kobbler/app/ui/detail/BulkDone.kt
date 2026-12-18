package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.BulkEpisodeAction
import dev.kobbler.app.data.BulkEpisodeResult

internal fun bulkDone(action: BulkEpisodeAction, result: BulkEpisodeResult): String {
    val n = result.episodesAffected
    if (n == 0) return "Nothing needed changing"
    val episodes = if (n == 1) "1 episode" else "$n episodes"
    return when (action) {
        BulkEpisodeAction.MarkWatched -> "Marked $episodes watched"
        BulkEpisodeAction.MarkUnwatched -> "Marked $episodes unwatched"
        BulkEpisodeAction.Unwant ->
            "Stopped looking for $episodes." + if (result.autoWantDisabled) " Auto-want is now off so they stay unwanted." else ""
    }
}
