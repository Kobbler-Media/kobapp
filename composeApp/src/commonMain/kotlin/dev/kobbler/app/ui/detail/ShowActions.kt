package dev.kobbler.app.ui.detail

import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Trailer
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.downloadShow
import dev.kobbler.app.offline.setAutoDownload
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.shortTime
import dev.kobbler.app.ui.detail.actions.EpisodeRef
import dev.kobbler.app.ui.detail.actions.ShowAction
import dev.kobbler.app.ui.detail.actions.ShowActionState
import dev.kobbler.app.ui.detail.actions.episodeAt
import dev.kobbler.app.ui.detail.actions.firstEpisode
import dev.kobbler.app.ui.detail.actions.showActions
import dev.kobbler.app.ui.detail.actions.streamsOfferedFor
import dev.kobbler.app.ui.detail.tvshow.upcomingLabel
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.offline.episodesPlayableOffline
import dev.kobbler.app.ui.offline.isAvailableOffline
import dev.kobbler.app.ui.offline.rememberShowDownloads
import dev.kobbler.app.ui.player.KeepAction
import dev.kobbler.app.ui.player.StreamOutlook
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.launch

@Composable
internal fun ShowActions(
    show: TvShow,
    accent: Color,
    selectedSeasonIdx: Int,
    api: KobblerApi?,
    watchedOverrides: SnapshotStateMap<String, Boolean>,
    wantOverrides: SnapshotStateMap<String, Boolean>,
    toast: ToastState,
    rating: MyRatingState?,
    want: ShowWantState?,
    onPlayEpisode: (Int, Int, Boolean) -> Unit,
    onRestarted: (ContinueEpisode?) -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
    exitDown: FocusRequester? = null,
    keep: KeepAction? = null,
    trailer: Trailer? = null,
    outlook: StreamOutlook = StreamOutlook.Ready,
    onStreamEpisodePick: ((Int, Int) -> Unit)? = null,
) {
    // Owned out here, not inside the menu: an item closes the menu before its request
    // finishes, and menu content is disposed on close -- a scope remembered in there
    // cancels the work that just started.
    val actionScope = rememberCoroutineScope()
    // Held out here, not in the action: menu content is disposed on close, so state
    // remembered in there resets to the fetched snapshot and offers "Add" again.
    var inList by remember(show.inWatchlist) { mutableStateOf(show.inWatchlist) }
    var confirmRewatch by remember { mutableStateOf(false) }
    val engine = LocalOfflineEngine.current
    val canStream = api?.canStream == true && supportsVideoPlayback
    val downloads = rememberShowDownloads(show, canStream)
    val streams = !isAvailableOffline(OfflineKind.Episode, show.continueEpisode?.episodeId)

    val state = ShowActionState(
        show = show,
        selectedSeasonIdx = selectedSeasonIdx,
        watched = watchedOverrides,
        wanted = wantOverrides,
        canPlayVideo = supportsVideoPlayback,
        onDevice = episodesPlayableOffline(),
        connected = api != null,
        canWant = want != null,
        downloads = downloads,
        canStream = canStream,
        canPickStream = onStreamEpisodePick != null,
        streamsOnDevice = !streams,
        outlook = outlook,
        canKeep = keep != null,
    )
    val pick = streamsOfferedFor(state)?.let { at -> onStreamEpisodePick?.let { open -> { open(at.seasonIdx, at.episodeIdx) } } }
    val tag: (EpisodeRef) -> String? = { at ->
        show.seasons.getOrNull(at.seasonIdx)?.let { season -> show.episodeAt(at)?.let { episodeTag(season.number, it.number) } }
    }
    val play: (EpisodeRef, Boolean) -> () -> Unit = { at, fromStart -> { onPlayEpisode(at.seasonIdx, at.episodeIdx, fromStart) } }
    val startOver: () -> Unit = {
        if (api != null) actionScope.launch {
            runCatching { api.setShowWatched(show.id, false) }
                .onSuccess {
                    show.seasons.forEach { s -> s.episodes.forEach { ep -> ep.id?.let { watchedOverrides[it] = false } } }
                    onRestarted(show.restartPoint())
                    toast.show("Starting ${show.title} over")
                }
                .onFailure { toast.show("Could not reset your progress") }
        }
    }

    val resumeAction: (String, Boolean, EpisodeRef, Int) -> RowAction = { key, fromInternet, at, position ->
        val total = show.episodeAt(at)?.runtimeMinutes?.times(60)
        RowAction(
            key = key, label = playLabel(started = true, fromInternet), icon = Lucide.Play, onClick = play(at, false),
            detail = tag(at),
            progress = total?.takeIf { it > 0 }?.let { position.toFloat() / it },
            remaining = total?.let { shortTime(it - position) },
            onPickStream = pick.takeIf { fromInternet },
        )
    }

    val actions = showActions(state).map { action ->
        when (action) {
            is ShowAction.Waiting -> waitingAction("action.stream", action.outlook)!!.copy(onPickStream = pick)
            is ShowAction.Resume -> resumeAction("action.resume", false, action.at, action.positionSeconds)
            is ShowAction.Stream ->
                if (action.positionSeconds > 0) resumeAction("action.stream", streams, action.at, action.positionSeconds)
                else RowAction("action.stream", playLabel(started = false, streams), Lucide.Play, play(action.at, false), detail = tag(action.at), onPickStream = pick)
            is ShowAction.Play ->
                RowAction("action.play", "Play", Lucide.Play, play(action.at, false), detail = tag(action.at))
            // One tap, no confirm: the button says what it does, and next-up is the first
            // unwatched episode after the last watched one, so replaying the first episode
            // of a show left watched would never move on from it.
            is ShowAction.Rewatch -> RowAction(
                key = "action.rewatch", label = "Rewatch", icon = Lucide.RotateCcw, detail = tag(action.at),
                onClick = {
                    startOver()
                    play(action.at, true)()
                },
            )
            // Nothing to press until it lands; the pill keeps its place so the row reads the
            // same as it will once there is something to play.
            is ShowAction.Upcoming -> RowAction(
                key = "action.upcoming", label = upcomingLabel(action.airDate, localToday()), icon = Lucide.Calendar,
                onClick = {}, detail = tag(action.at), enabled = false,
            )
            is ShowAction.NextEpisode ->
                RowAction("action.playNext", "Next episode", Lucide.SkipForward, play(action.at, false), detail = tag(action.at))
            is ShowAction.FromStart ->
                RowAction("action.fromStart", "From start", Lucide.RotateCcw, play(action.at, true))
            is ShowAction.WantEpisode -> RowAction(
                key = "action.want",
                label = listOfNotNull("Want", tag(action.at)).joinToString(" "),
                icon = Lucide.Bookmark,
                onClick = {
                    // Optimistic: the request only enqueues a search, so `show` reports the
                    // same thing back and the action would re-offer itself.
                    wantOverrides[action.episodeId] = true
                    actionScope.launch {
                        runCatching { api?.wantEpisode(action.episodeId) }
                            .onSuccess { toast.show("Added to wanted") }
                            .onFailure {
                                wantOverrides.remove(action.episodeId)
                                toast.show("Could not want that episode")
                            }
                    }
                },
            )
            ShowAction.DownloadAll ->
                RowAction("downloadShow", "Save all episodes offline", Lucide.HardDriveDownload, { engine?.downloadShow(show, canStream) }, caption = "Save all")
            ShowAction.AutoDownload -> {
                val following = downloads?.following == true
                RowAction(
                    "autoDownload", "Save new episodes offline", Lucide.ArrowDownToLine,
                    { engine?.setAutoDownload(show, !following, canStream) }, selected = following, caption = "Save new",
                )
            }
            ShowAction.StartOver ->
                RowAction("rewatch", "Rewatch from the start", Lucide.RotateCcw, { confirmRewatch = true }, caption = "Rewatch")
            is ShowAction.WantShow -> RowAction(
                key = "want",
                label = if (want?.mode != "none") "Wanted" else "Want",
                icon = if (want?.mode != "none") Lucide.BookmarkFilled else Lucide.Bookmark,
                tint = if (want?.mode != "none") KobappTheme.colors.warn else null,
                prominent = action.prominent && want?.mode == "none",
                onClick = { want?.picking = true },
            )
            ShowAction.Watchlist -> watchlistAction(
                inList = inList,
                toast = toast,
                scope = actionScope,
                onChanged = { inList = it },
                toggle = { on -> if (on) api?.addToWatchlist("show", show.id) else api?.removeFromWatchlist("show", show.id) },
            )
            ShowAction.Keep -> keepAction(keep!!)
        }
    }.withTrailer(trailer, toast) + listOfNotNull(rating?.let(::rateAction))

    if (confirmRewatch && api != null) {
        RewatchDialog(
            title = show.title,
            onDismiss = { confirmRewatch = false },
            onConfirm = {
                confirmRewatch = false
                startOver()
            },
        )
    }

    val hasFile = show.seasons.any { s -> s.episodes.any { it.filePath != null } }
    DetailActionRow(actions.inTitleRow(wide, hasFile), accent, wide, modifier, exitDown)
}

@Composable
internal fun RewatchDialog(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val colors = KobappTheme.colors
    KobDialog(
        title = "Rewatch $title?",
        onDismiss = onDismiss,
        confirmButton = {
            KobButton(
                text = "Start over",
                onClick = onConfirm,
                style = KobButtonStyle.Primary,
                modifier = Modifier.focusKey("rewatch.confirm", preferredEntry = true),
            )
        },
        dismissButton = {
            KobButton(text = "Cancel", onClick = onDismiss, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("rewatch.cancel"))
        },
    ) {
        Text(
            "Every episode goes back to unwatched and Resume starts again from the first episode.",
            color = colors.textMd,
            style = KobappTheme.type.body,
        )
    }
}

internal fun TvShow.restartPoint(): ContinueEpisode? {
    val at = firstEpisode { it.filePath != null } ?: firstEpisode { true } ?: return null
    val id = episodeAt(at)?.id ?: return null
    return ContinueEpisode(seasonIdx = at.seasonIdx, episodeIdx = at.episodeIdx, episodeId = id)
}

internal fun episodeTag(season: Int, episode: Int) = "S$season E$episode"
