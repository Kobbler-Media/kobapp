package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.BulkEpisodeAction
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.ui.offline.SeasonDownloadItems
import dev.kobbler.app.ui.offline.seasonHasDownloadActions
import kotlinx.coroutines.launch

/**
 * What can be done to the selected season, opened from the strip that selects it. In the
 * show's own menu these sat beside whole-show actions and had to name a season the viewer
 * may not have realised was selected. Null when there is nothing to offer.
 */
@Composable
internal fun seasonMenu(
    show: TvShow,
    season: Season?,
    api: KobblerApi?,
    watchedOverrides: SnapshotStateMap<String, Boolean>,
    wantOverrides: SnapshotStateMap<String, Boolean>,
    toast: ToastState,
    accent: Color,
    fallbackFocus: FocusRequester? = null,
): (@Composable ColumnScope.(close: () -> Unit) -> Unit)? {
    // Owned out here: menu content is disposed on close, cancelling anything it launched.
    val scope = rememberCoroutineScope()
    if (api == null || season == null) return null
    val listed = season.episodes.filter { it.id != null }
    val unwatched = listed.filterNot { it.isWatchedNow(watchedOverrides) }
    val watched = listed.filter { it.isWatchedNow(watchedOverrides) }
    val wanted = if (api.canWant) listed.filter { it.isWantedNow(wantOverrides) } else emptyList()
    val canWant = season.id != null && season.episodes.any { it.canBeWanted(api.canWant) && !it.isWantedNow(wantOverrides) }
    val canStream = api.canStream && supportsVideoPlayback
    val canDownload = seasonHasDownloadActions(season, canStream)
    if (unwatched.isEmpty() && watched.isEmpty() && wanted.isEmpty() && !canWant && !canDownload) return null

    fun bulk(action: BulkEpisodeAction, episodes: List<Episode>, overrides: SnapshotStateMap<String, Boolean>, value: Boolean) {
        val ids = episodes.mapNotNull { it.id }
        val before = ids.associateWith { overrides[it] }
        ids.forEach { overrides[it] = value }
        scope.launch {
            try {
                runCatching { api.bulkEpisodes(ids, action) }
                    .onSuccess { toast.show(bulkDone(action, it)) }
                    .onFailure {
                        before.forEach { (id, was) -> if (was == null) overrides.remove(id) else overrides[id] = was }
                        toast.show("Could not change ${season.label.lowercase()}")
                    }
            } finally {
                // Acting on the last of it removes this menu, and its focus with it.
                runCatching { fallbackFocus?.requestFocus() }
            }
        }
    }

    return { close ->
        if (canDownload) SeasonDownloadItems(show, season, canStream, accent, scope, close)
        if (unwatched.isNotEmpty()) {
            OverflowItem(
                key = "markSeasonWatched",
                icon = Icons.Outlined.Visibility,
                label = "Mark ${season.label.lowercase()} watched",
                accent = accent,
                onClick = {
                    close()
                    bulk(BulkEpisodeAction.MarkWatched, unwatched, watchedOverrides, true)
                },
            )
        }
        if (watched.isNotEmpty()) {
            OverflowItem(
                key = "markSeasonUnwatched",
                icon = Icons.Outlined.VisibilityOff,
                label = "Mark ${season.label.lowercase()} unwatched",
                accent = accent,
                onClick = {
                    close()
                    bulk(BulkEpisodeAction.MarkUnwatched, watched, watchedOverrides, false)
                },
            )
        }
        if (canWant) {
            OverflowItem(
                key = "wantSeason",
                icon = Icons.Outlined.BookmarkBorder,
                label = "Want ${season.label.lowercase()}",
                accent = accent,
                onClick = {
                    close()
                    val missing = season.episodes.filter { it.id != null && it.canBeWanted(api.canWant) }
                    missing.forEach { wantOverrides[it.id!!] = true }
                    scope.launch {
                        runCatching { api.wantSeason(season.id) }
                            .onSuccess { toast.show("${season.label} added to wanted") }
                            .onFailure {
                                missing.forEach { wantOverrides.remove(it.id!!) }
                                toast.show("Could not want that season")
                            }
                    }
                },
            )
        }
        if (wanted.isNotEmpty()) {
            OverflowItem(
                key = "unwantSeason",
                icon = Icons.Outlined.BookmarkRemove,
                label = "Unwant ${season.label.lowercase()}",
                accent = accent,
                onClick = {
                    close()
                    bulk(BulkEpisodeAction.Unwant, wanted, wantOverrides, false)
                },
            )
        }
    }
}
