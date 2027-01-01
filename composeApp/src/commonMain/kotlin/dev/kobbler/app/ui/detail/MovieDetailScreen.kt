package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.MovieExtra
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.Trailer
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.offline.downloadMovie
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.PrefetchToDisk
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.shortTime
import dev.kobbler.app.ui.detail.actions.MovieAction
import dev.kobbler.app.ui.detail.actions.MovieActionState
import dev.kobbler.app.ui.detail.actions.movieActions
import dev.kobbler.app.ui.detail.actions.offersStreams
import dev.kobbler.app.ui.detail.manage.MovieManage
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.offline.offlineRowAction
import dev.kobbler.app.ui.offline.rememberOfflineItem
import dev.kobbler.app.ui.offline.rememberOnline
import dev.kobbler.app.ui.player.KeepAction
import dev.kobbler.app.ui.player.StreamOutlook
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
    outlook: StreamOutlook = StreamOutlook.Ready,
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
    val rating = rememberMyRating(RatedKind.Movie, movie.id, api, toast)
    val kids = rememberMovieKidsAccess(movie, api, toast)
    val replace = rememberReplaceFile(LibraryMedia.Movie, movie.id, api, toast)
    val files by rememberFilesOnDisk(LibraryMedia.Movie, movie.id, movie.filePath, api)
    val scope = rememberCoroutineScope()
    var wanted by remember(movie.id, movie.isWanted) { mutableStateOf(movie.isWanted) }
    val onWant: (Boolean) -> Unit = { want ->
        wanted = want
        scope.launch {
            runCatching { if (want) api.wantMovieById(movie.id) else api.unwantMovie(movie.id) }
                .onFailure { wanted = !want }
        }
    }
    val manage: (@Composable () -> Unit)? = if (!api.canWant || !rememberOnline()) null else {
        { MovieManage(movie, wanted, onWant, kids, replace, files) }
    }
    val release = if (movie.filePath == null) releaseLine(movie.releaseDates, movie.releaseDate, localToday()) else null
    MovieDetailLayout(
        movie = movie,
        formFactor = formFactor,
        accent = accent,
        onBack = onBack,
        modifier = modifier,
        lines = movieFacts(movie, released = release == null, files.summary()),
        manage = manage,
        facts = { MovieFacts(movie, online.scores, rating, release) },
        extras = { gutter ->
            Column(verticalArrangement = Arrangement.spacedBy(detailSectionGap(formFactor))) {
                if (onPlayExtra != null && extras.isNotEmpty()) MovieExtrasRow(extras, accent, onPlayExtra, Modifier.fillMaxWidth().padding(horizontal = gutter))
                ExtraRails(online, api, gutter)
            }
        },
        actions = { wide, anchor ->
            ActionRow(
                movie = movie, api = api, accent = accent, rating = rating,
                wanted = wanted, onWant = onWant,
                onPlay = onPlay, onStream = onStream, onStreamPick = onStreamPick, outlook = outlook,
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
    if (rating != null) MyRatingDialog(rating, movie.title)
    if (kids != null) KidsAccessDialog(kids, accent)
    if (replace != null) ReplaceFileDialogs(replace, accent)
}

@Composable
private fun ActionRow(
    movie: Movie,
    api: KobblerApi,
    accent: Color,
    rating: MyRatingState?,
    wanted: Boolean,
    onWant: (Boolean) -> Unit,
    onPlay: (fromStart: Boolean) -> Unit,
    onStream: ((fromStart: Boolean) -> Unit)?,
    onStreamPick: (() -> Unit)?,
    outlook: StreamOutlook,
    onWatchedChanged: (Boolean) -> Unit,
    onPlayDiscMenus: (() -> Unit)?,
    keep: KeepAction?,
    trailer: Trailer?,
    toast: ToastState,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val play: (Boolean) -> Unit = if (movie.filePath != null) onPlay else (onStream ?: onPlay)
    val total = movie.runtimeMinutes?.times(60)
    var inList by remember(movie.inWatchlist) { mutableStateOf(movie.inWatchlist) }
    // Owned by the row, not the menu: an item closes the menu, disposing its content,
    // before its request finishes.
    val actionScope = rememberCoroutineScope()
    val engine = LocalOfflineEngine.current
    val download = rememberOfflineItem(OfflineKind.Movie, movie.id)
    val streams = movie.filePath == null && download?.state != OfflineState.Complete

    val state = MovieActionState(
        movie = movie.copy(wantStatus = if (wanted) "wanted" else null),
        canPlayVideo = supportsVideoPlayback,
        canStream = onStream != null,
        canPickStream = onStreamPick != null,
        outlook = outlook,
        offline = !rememberOnline(),
        playableOffline = download?.state == OfflineState.Complete,
        canDownload = engine != null,
        downloadStarted = download != null,
        canWant = api.canWant,
        canKeep = keep != null,
        hasDiscMenus = onPlayDiscMenus != null,
    )
    val pick = onStreamPick.takeIf { offersStreams(state) }
    val actions = movieActions(state).map { action ->
        when (action) {
            is MovieAction.Waiting -> waitingAction("play", action.outlook)!!.copy(onPickStream = pick)
            is MovieAction.Resume -> RowAction(
                key = "play", label = playLabel(started = true, streams), icon = Lucide.Play, onClick = { play(false) },
                progress = total?.takeIf { it > 0 }?.let { action.positionSeconds.toFloat() / it },
                remaining = total?.let { shortTime(it - action.positionSeconds) },
                onPickStream = pick,
            )
            MovieAction.Play -> RowAction("play", playLabel(started = false, streams), Lucide.Play, { play(true) }, onPickStream = pick)
            MovieAction.WatchAgain -> RowAction("play", if (streams) "Stream again" else "Watch again", if (streams) Lucide.Play else Lucide.RotateCcw, { play(true) }, onPickStream = pick)
            MovieAction.FromStart -> RowAction("fromStart", "From start", Lucide.RotateCcw, { play(true) })
            MovieAction.DiscMenus -> RowAction("discMenus", "Disc menu", Lucide.Disc, { onPlayDiscMenus?.invoke() })
            MovieAction.Download -> offlineRowAction(download, accent, { engine?.downloadMovie(movie) }, label = "Download", key = "download")
            is MovieAction.Want -> RowAction(
                key = "want",
                label = if (action.wanted) "Wanted" else "Want",
                icon = if (action.wanted) Lucide.BookmarkFilled else Lucide.Bookmark,
                tint = if (action.wanted) colors.warn else null,
                prominent = action.prominent,
                onClick = { onWant(!action.wanted) },
            )
            is MovieAction.SetWatched -> RowAction(
                key = "watched",
                label = if (action.watched) "Mark as watched" else "Mark as unwatched",
                icon = if (action.watched) Lucide.Eye else Lucide.EyeOff,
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
        }
    }.withTrailer(trailer, toast) + listOfNotNull(rating?.let(::rateAction))
    DetailActionRow(actions.inTitleRow(wide, hasFile = movie.filePath != null), accent, wide, modifier)
}
