package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.data.Season
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.offline.savableOffline
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.detail.ChooseStreamLabel
import dev.kobbler.app.ui.detail.ReplaceFileDialogs
import dev.kobbler.app.ui.detail.ReplaceFileIcon
import dev.kobbler.app.ui.detail.ReplaceFileLabel
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.detail.ToastState
import dev.kobbler.app.ui.detail.isWantedNow
import dev.kobbler.app.ui.detail.isWatchedNow
import dev.kobbler.app.ui.detail.line
import dev.kobbler.app.ui.detail.rememberReplaceFile
import dev.kobbler.app.ui.detail.rowEndsHere
import dev.kobbler.app.ui.offline.offlineRowAction
import dev.kobbler.app.ui.offline.rememberOfflineItem
import dev.kobbler.app.ui.offline.rememberOnline
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.launch

/** What to do with the episodes of a show that has no place in the library, which have no ids of their own. */
class UnlistedEpisodes(
    val setWanted: (Episode, Boolean) -> Unit,
    val markWatched: (Episode) -> Unit,
    val markEarlier: (Episode) -> Unit,
    val save: ((Episode) -> Unit)?,
)

// `EpisodeGrid.svelte`: two columns once 1500 px of list stand between the web's 48 px gutters, 24 px
// between what lights up behind two rows, which here reaches RowInset past each of them.
private val TwoColumnPage = 1500.dp + 48.dp * 2
private val ColumnGap = 24.dp + RowInset * 2

internal fun episodeColumns(formFactor: FormFactor, pageWidth: Dp): Int =
    if (formFactor == FormFactor.Desktop && pageWidth >= TwoColumnPage) 2 else 1

fun LazyListScope.episodeList(
    season: Season?,
    seasonIdx: Int,
    accent: Color,
    artTone: Color,
    /** Stands in for a still nobody has. */
    fallbackArt: String?,
    currentEpisodeId: String?,
    api: KobblerApi?,
    watchedOverrides: SnapshotStateMap<String, Boolean>,
    onPlayEpisode: (Int, Int, Boolean) -> Unit,
    onStreamEpisode: ((Int, Int) -> Unit)?,
    onStreamEpisodePick: ((Int, Int) -> Unit)?,
    wantOverrides: SnapshotStateMap<String, Boolean>,
    columns: Int,
    seasonFocus: SeasonFocus? = null,
    isUpcoming: ((Episode) -> Boolean)? = null,
    onDownload: ((Episode) -> Unit)? = null,
    toast: ToastState? = null,
    onEpisodeDetails: ((String) -> Unit)? = null,
    unlisted: UnlistedEpisodes? = null,
) {
    if (season == null) return
    // Above the first row is the tab strip, and a geometric search up out of the list
    // lands on whichever tab sits nearest the row's centre — the last season, never the
    // one being listed. Redirected on leaving the first row rather than on its body, so
    // it holds from the row's menu as well.
    val firstRow = if (seasonFocus != null) {
        Modifier.focusProperties {
            onExit = { if (requestedFocusDirection == FocusDirection.Up) seasonFocus.tabs.requestFocus() }
        }.focusGroup()
    } else {
        Modifier
    }
    @Composable
    fun Listed(idx: Int, ep: Episode, modifier: Modifier) {
        val online = rememberOnline()
        val canPlayLocal = ep.filePath != null && supportsVideoPlayback
        val canStream = onStreamEpisode != null && supportsVideoPlayback
        val airsSoon = isUpcoming?.invoke(ep) ?: (!canPlayLocal && ep.filePath == null && !canStream)
        val savesStream = !canPlayLocal && canStream && !airsSoon && ep.savableOffline(canStream)
        val offline = rememberOfflineItem(OfflineKind.Episode, ep.id)
        val savedHere = offline?.state == OfflineState.Complete
        val streams = canStream && !canPlayLocal && !airsSoon && !savedHere
        val watched = ep.isWatchedNow(watchedOverrides)
        val wanted = ep.isWantedNow(wantOverrides)
        val scope = rememberCoroutineScope()
        val replace = toast?.let { rememberReplaceFile(LibraryMedia.Episode, ep.id.takeIf { ep.filePath != null && online }, api, it) }
        if (replace != null) ReplaceFileDialogs(replace, accent)
        val details = if (onEpisodeDetails != null && ep.id != null && online) { { onEpisodeDetails(ep.id) } } else null
        val menu = buildList {
            if (streams && onStreamEpisodePick != null) {
                add(RowAction("streams", ChooseStreamLabel, Lucide.ListVideo, { onStreamEpisodePick(seasonIdx, idx) }))
            }
            val setWanted: ((Boolean) -> Unit)? = when {
                api?.canWant == true && ep.id != null && ep.filePath == null -> { want ->
                    // Optimistic like the watched toggle: the round-trip enqueues a
                    // search, so the row is the only thing that can answer the tap.
                    wantOverrides[ep.id] = want
                    scope.launch { runCatching { api.setEpisodeWanted(ep.id, want, toast) }.onFailure { wantOverrides[ep.id] = !want } }
                }
                unlisted != null -> { want -> unlisted.setWanted(ep, want) }
                else -> null
            }
            if (setWanted != null) {
                add(RowAction("want", if (wanted) "Stop looking for it" else "Want this episode", if (wanted) Lucide.BookmarkFilled else Lucide.Bookmark, { setWanted(!wanted) }))
            }
            if (api != null && ep.id != null) {
                add(
                    RowAction("watched", if (watched) "Mark as unwatched" else "Mark as watched", if (watched) Lucide.EyeOff else Lucide.Eye, {
                        // Optimistic: the row is the only feedback a tap gets, and the
                        // round-trip is long enough to read as a dead control.
                        watchedOverrides[ep.id] = !watched
                        scope.launch { runCatching { api.setEpisodeWatched(ep.id, !watched) }.onFailure { watchedOverrides[ep.id] = watched } }
                    }),
                )
                if (idx > 0) add(
                    RowAction("earlier", "Mark earlier episodes watched", Lucide.CheckCheck, {
                        val earlier = season.episodes.take(idx).mapNotNull { it.id }.filterNot { it in watchedOverrides }
                        earlier.forEach { watchedOverrides[it] = true }
                        scope.launch { runCatching { api.markEarlierEpisodesWatched(ep.id) }.onFailure { earlier.forEach(watchedOverrides::remove) } }
                    }),
                )
            }
            if (unlisted != null) {
                add(RowAction("watched", "Mark as watched", Lucide.Eye, { unlisted.markWatched(ep) }))
                if (idx > 0) add(RowAction("earlier", "Mark earlier episodes watched", Lucide.CheckCheck, { unlisted.markEarlier(ep) }))
            }
            val save = if (ep.id != null) onDownload else unlisted?.save
            if (save != null && (canPlayLocal || savesStream)) {
                add(offlineRowAction(offline, accent, { save(ep) }, label = "Save offline", key = "download"))
            }
            if (replace != null) add(RowAction("replace", ReplaceFileLabel, ReplaceFileIcon, replace::start))
        }
        EpisodeRow(
            episode = ep,
            accent = accent,
            isCurrent = currentEpisodeId != null && ep.id == currentEpisodeId,
            onPlay = {
                if (ep.filePath != null) onPlayEpisode(seasonIdx, idx, false)
                else if (onStreamEpisode != null) onStreamEpisode(seasonIdx, idx)
            }.takeIf { canPlayLocal || canStream },
            onDetails = details,
            menu = menu,
            note = ep.fileCopy?.takeIf { api?.canWant == true }?.let { "Copy: ${it.line()}" },
            airsSoon = airsSoon,
            // Scoped per season: without it every season registers `episode.1`, and a restore
            // after recomposition hands focus to whichever season claimed the key last.
            modifier = modifier.focusKeyGroup("season.${season.number}"),
            entry = seasonFocus?.episodes?.takeIf { idx == 0 },
        ) { width, playShown, place ->
            EpisodeThumbnail(
                // Toggling watched clears the saved position, which `ep` cannot know.
                episode = if (ep.id != null && ep.id in watchedOverrides) ep.copy(watchProgress = null) else ep,
                art = ep.thumbnailUrl ?: fallbackArt,
                accent = accent,
                artTone = artTone,
                watched = watched,
                state = when {
                    airsSoon -> EpisodeHere.Coming
                    canPlayLocal || savedHere -> EpisodeHere.Yes
                    wanted -> EpisodeHere.Wanted
                    streams -> EpisodeHere.Streams
                    else -> EpisodeHere.No
                },
                offline = offline,
                playShown = playShown,
                modifier = place.width(width),
            )
        }
    }
    itemsIndexed(
        season.episodes.chunked(columns),
        key = { line, episodes -> episodes.first().id ?: "${season.number}:${line * columns}" },
        contentType = { _, _ -> "episodes" },
    ) { line, episodes ->
        val lineGap = if (LocalFormFactor.current == FormFactor.Desktop) 4.dp else 0.dp
        Row(
            (if (line == 0) firstRow else Modifier.padding(top = lineGap)).rowEndsHere(),
            horizontalArrangement = Arrangement.spacedBy(ColumnGap),
        ) {
            episodes.forEachIndexed { column, ep ->
                key(ep.id ?: column) { Listed(line * columns + column, ep, Modifier.weight(1f)) }
            }
            repeat(columns - episodes.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
