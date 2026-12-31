package dev.kobbler.app.ui.detail

import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.offline.downloadMovie
import dev.kobbler.app.ui.detail.actions.MovieAction
import dev.kobbler.app.ui.detail.actions.MovieActionState
import dev.kobbler.app.ui.detail.actions.movieActions
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.offline.offlineRowAction
import dev.kobbler.app.ui.offline.rememberOfflineItem
import dev.kobbler.app.ui.offline.rememberOnline

import dev.kobbler.app.ui.components.PrefetchToDisk
import dev.kobbler.app.ui.components.playIcon
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.remainingLabel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.data.LibraryStatus
import dev.kobbler.app.data.localToday
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.MovieExtra
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.Trailer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.produceState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.deviceRegion
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.KeepAction
import kotlinx.coroutines.launch

@Composable
fun MovieDetailScreen(
    movie: Movie,
    api: KobblerApi,
    formFactor: FormFactor,
    onBack: () -> Unit,
    onPlay: (fromStart: Boolean) -> Unit,
    onWatchedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onStream: ((fromStart: Boolean) -> Unit)? = null,
    onStreamPick: (() -> Unit)? = null,
    streaming: StreamingAvailability = StreamingAvailability.Hidden,
    keep: KeepAction? = null,
    onPlayExtra: ((MovieExtra) -> Unit)? = null,
    onPlayDiscMenus: (() -> Unit)? = null,
) {
    val accent = KobappTheme.colors.accMovies
    val extras by produceState(emptyList<MovieExtra>(), movie.id, movie.filePath) {
        if (onPlayExtra != null && movie.filePath != null) value = runCatching { api.getMovieExtras(movie.id) }.getOrDefault(emptyList())
    }
    val online = rememberTitleExtras(api, "movie", movie.tmdbId)
    val toast = rememberToastState()
    // The player opens on the logo; fetched only then, it was the last thing to appear.
    PrefetchToDisk(listOfNotNull(movie.logoUrl))
    val releaseStrip: @Composable () -> Unit = {
        ReleaseAvailabilityStrip(
            releaseAvailability(
                movie.releaseDate, movie.year.takeIf { it > 0 }, movie.releaseDates, deviceRegion,
                localToday(), streaming, LibraryStatus.Wanted,
            ),
            accent,
        )
    }
    MovieDetailLayout(
        movie = movie,
        formFactor = formFactor,
        accent = accent,
        onBack = onBack,
        modifier = modifier,
        aside = releaseStrip.takeIf { movie.filePath == null && movie.isWanted },
        meta = { MovieMeta(movie, online.scores) },
        extras = { gutter ->
            if (onPlayExtra != null && extras.isNotEmpty()) {
                MovieExtrasRow(extras, accent, onPlayExtra, Modifier.fillMaxWidth().padding(horizontal = gutter).padding(bottom = 28.dp))
            }
            ExtraRails(online, api, gutter)
        },
        actions = { wide, anchor ->
            ActionRow(
                movie = movie, api = api, accent = accent,
                onPlay = onPlay, onStream = onStream, onStreamPick = onStreamPick,
                onWatchedChanged = onWatchedChanged,
                onPlayDiscMenus = onPlayDiscMenus.takeIf { movie.filePath != null && movie.isDiscImage },
                keep = keep,
                trailer = online.trailer,
                toast = toast,
                wide = wide,
                modifier = anchor,
            )
        },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
}

@Composable
private fun ActionRow(
    movie: Movie,
    api: KobblerApi,
    accent: Color,
    onPlay: (fromStart: Boolean) -> Unit,
    onStream: ((fromStart: Boolean) -> Unit)?,
    onStreamPick: (() -> Unit)?,
    onWatchedChanged: (Boolean) -> Unit,
    onPlayDiscMenus: (() -> Unit)?,
    keep: KeepAction?,
    trailer: Trailer?,
    toast: ToastState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val kids = rememberMovieKidsAccess(movie, api, toast)
    val replace = rememberReplaceFile(LibraryMedia.Movie, movie.id, api, toast)
    val rating = rememberMyRating(RatedKind.Movie, movie.id, api, toast)
    val play: (Boolean) -> Unit = if (movie.filePath != null) onPlay else (onStream ?: onPlay)
    val total = movie.runtimeMinutes?.times(60)
    var inList by remember(movie.inWatchlist) { mutableStateOf(movie.inWatchlist) }
    var wantedHere by remember(movie.id) { mutableStateOf<Boolean?>(null) }
    // Owned by the row, not the menu: an item closes the menu, disposing its content,
    // before its request finishes.
    val actionScope = rememberCoroutineScope()
    val engine = LocalOfflineEngine.current
    val download = rememberOfflineItem(OfflineKind.Movie, movie.id)
    val streams = movie.filePath == null && download?.state != OfflineState.Complete

    val plan = movieActions(
        MovieActionState(
            movie = wantedHere?.let { movie.copy(wantStatus = if (it) "wanted" else null) } ?: movie,
            canPlayVideo = supportsVideoPlayback,
            canStream = onStream != null,
            canPickStream = onStreamPick != null,
            offline = !rememberOnline(),
            playableOffline = download?.state == OfflineState.Complete,
            canDownload = engine != null,
            downloadStarted = download != null,
            canWant = api.canWant,
            canKeep = keep != null,
            canManageKids = kids != null,
            canReplace = replace != null,
            hasDiscMenus = onPlayDiscMenus != null,
        ),
    )
    val actions = plan.map { action ->
        when (action) {
            is MovieAction.Resume -> RowAction(
                key = "play", label = playLabel(started = true, streams), icon = playIcon(streams), onClick = { play(false) },
                progress = total?.takeIf { it > 0 }?.let { action.positionSeconds.toFloat() / it },
                remaining = total?.let { remainingLabel(it - action.positionSeconds) },
            )
            MovieAction.Play -> RowAction("play", playLabel(started = false, streams), playIcon(streams), { play(true) })
            MovieAction.WatchAgain -> RowAction("play", if (streams) "Stream again" else "Watch again", if (streams) playIcon(true) else Icons.Outlined.Replay, { play(true) })
            MovieAction.FromStart -> RowAction("fromStart", "From start", Icons.Outlined.Replay, { play(true) })
            MovieAction.DiscMenus -> RowAction("discMenus", "Disc menu", Icons.Outlined.Album, { onPlayDiscMenus?.invoke() })
            MovieAction.Download -> offlineRowAction(download, accent, { engine?.downloadMovie(movie) }, label = "Download", key = "download")
            MovieAction.Streams -> RowAction("streams", "Streams", Icons.Outlined.Tune, { onStreamPick?.invoke() })
            is MovieAction.Want -> RowAction(
                key = "want",
                label = if (action.wanted) "Wanted" else "Want",
                icon = if (action.wanted) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                tint = if (action.wanted) colors.warn else null,
                onClick = {
                    val want = !action.wanted
                    wantedHere = want
                    actionScope.launch {
                        runCatching { if (want) api.wantMovieById(movie.id) else api.unwantMovie(movie.id) }
                            .onFailure { wantedHere = !want }
                    }
                },
            )
            is MovieAction.SetWatched -> RowAction(
                key = "watched",
                label = if (action.watched) "Mark watched" else "Mark unwatched",
                caption = if (action.watched) "Watched" else "Unwatched",
                icon = if (action.watched) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                onClick = {
                    onWatchedChanged(action.watched)
                    actionScope.launch {
                        try { api.setMovieWatched(movie.id, action.watched) }
                        catch (_: Exception) { onWatchedChanged(!action.watched) }
                    }
                },
            )
            MovieAction.Watchlist -> watchlistAction(
                inList = inList,
                toast = toast,
                scope = actionScope,
                onChanged = { inList = it },
                toggle = { on -> if (on) api.addToWatchlist("movie", movie.id) else api.removeFromWatchlist("movie", movie.id) },
            )
            MovieAction.Keep -> keepAction(keep!!)
            MovieAction.Kids -> kidsAction(kids!!)
            MovieAction.Replace -> replaceFileAction(replace!!)
        }
    }.withTrailer(trailer, toast) + listOfNotNull(rating?.let(::rateAction))
    if (rating != null) MyRatingDialog(rating, movie.title, accent)
    if (kids != null) KidsAccessDialog(kids, accent)
    if (replace != null) ReplaceFileDialogs(replace, accent)
    DetailActionRow(actions = actions, accent = accent, wide = wide, modifier = modifier)
}
