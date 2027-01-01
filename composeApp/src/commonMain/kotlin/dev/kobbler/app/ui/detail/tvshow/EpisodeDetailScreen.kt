package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.shortTime
import dev.kobbler.app.ui.detail.DetailActionRow
import dev.kobbler.app.ui.detail.ExtraRails
import dev.kobbler.app.ui.detail.MovieDetailLayout
import dev.kobbler.app.ui.detail.MyRatingDialog
import dev.kobbler.app.ui.detail.MyRatingState
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.detail.TitleFacts
import dev.kobbler.app.ui.detail.ToastOverlay
import dev.kobbler.app.ui.detail.ToastState
import dev.kobbler.app.ui.detail.episodeTag
import dev.kobbler.app.ui.detail.leadThen
import dev.kobbler.app.ui.detail.movieFacts
import dev.kobbler.app.ui.detail.rateAction
import dev.kobbler.app.ui.detail.rememberFilesOnDisk
import dev.kobbler.app.ui.detail.rememberMyRating
import dev.kobbler.app.ui.detail.rememberTitleExtras
import dev.kobbler.app.ui.detail.rememberToastState
import dev.kobbler.app.ui.detail.runtimeFact
import dev.kobbler.app.ui.detail.summary
import dev.kobbler.app.ui.detail.titleScores
import dev.kobbler.app.ui.detail.waitingAction
import dev.kobbler.app.ui.detail.wordsFact
import dev.kobbler.app.ui.offline.isAvailableOffline
import dev.kobbler.app.ui.player.StreamOutlook
import kotlinx.coroutines.launch

internal const val EpisodeStillTag = "episode-still"

@Composable
fun EpisodeDetailScreen(
    page: EpisodePage,
    api: KobblerApi,
    formFactor: FormFactor,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onOpenShow: () -> Unit,
    onOpenEpisode: (String) -> Unit,
    modifier: Modifier = Modifier,
    outlook: StreamOutlook = StreamOutlook.Ready,
    onStreams: (() -> Unit)? = null,
    onWatchedChanged: (Boolean) -> Unit = {},
) {
    val show = page.show
    val episode = page.episode
    val accent = KobappTheme.colors.accTv
    val toast = rememberToastState()
    val today = remember { localToday() }
    val head = remember(page) {
        Movie(
            id = episode.id.orEmpty(),
            title = show.title,
            year = 0,
            posterUrl = show.posterUrl,
            backdropUrl = show.backdropUrl,
            logoUrl = show.logoUrl,
            synopsis = episode.synopsis,
            cast = page.cast,
            directors = page.directors,
            writers = page.writers,
        )
    }
    val files by rememberFilesOnDisk(LibraryMedia.Episode, episode.id, episode.filePath, api)
    val previous = page.neighbour(-1)
    val next = page.neighbour(1)
    val rating = rememberMyRating(RatedKind.Episode, episode.id, api, toast)
    val online = rememberTitleExtras(api, "tv", show.tmdbId)
    MovieDetailLayout(
        movie = head,
        formFactor = formFactor,
        accent = accent,
        onBack = onBack,
        modifier = modifier,
        lines = movieFacts(head, onDisk = files.summary(), season = page.season.label),
        heading = "${episodeTag(page.season.number, episode.number)} · ${episode.title}",
        facts = {
            TitleFacts(
                scores = titleScores(page.rating, null, rating),
                facts = listOf(wordsFact(episode.airDate?.let { airDateLabel(it, today) }), runtimeFact(episode.duration)),
                about = listOf("Watched".takeIf { episode.isWatched }),
            )
        },
        actions = { wide, anchor -> EpisodeActions(page, api, accent, toast, rating, wide, outlook, onPlay, onStreams, onWatchedChanged, onOpenShow, anchor) },
        afterFacts = if (previous == null && next == null) null else {
            { EpisodeNeighbours(previous, next, show.backdropUrl ?: show.posterUrl, accent, onOpenEpisode) }
        },
        extras = if (online.rows.isEmpty()) null else ({ gutter -> ExtraRails(online, api, gutter) }),
        picture = episode.thumbnailUrl?.let { still ->
            { place -> StripedArt(still, accent, place.testTag(EpisodeStillTag).aspectRatio(16f / 9f).clip(KobappTheme.shapes.card)) }
        },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
    if (rating != null) MyRatingDialog(rating, episode.title)
}

@Composable
private fun EpisodeActions(
    page: EpisodePage,
    api: KobblerApi,
    accent: Color,
    toast: ToastState,
    rating: MyRatingState?,
    wide: Boolean,
    outlook: StreamOutlook,
    onPlay: () -> Unit,
    onStreams: (() -> Unit)?,
    onWatchedChanged: (Boolean) -> Unit,
    onOpenShow: () -> Unit,
    modifier: Modifier,
) {
    val episode = page.episode
    val id = episode.id ?: return
    val scope = rememberCoroutineScope()
    var watched by remember(page) { mutableStateOf(episode.isWatched) }
    var wanted by remember(page) { mutableStateOf(episode.isWanted) }
    val savedHere = isAvailableOffline(OfflineKind.Episode, id)
    val today = remember { localToday() }
    val streams = episode.filePath == null && !savedHere
    val airs = episode.airDate?.takeIf { streams && it > today }
    val playable = supportsVideoPlayback && (!streams || (api.canStream && airs == null))
    val nothing = playable && streams && outlook == StreamOutlook.None
    // Marking it either way clears the saved position on the server.
    val progress = episode.watchProgress?.takeIf { it > 0f && it < 1f && watched == episode.isWatched }

    val actions = buildList {
        if (playable) {
            add(
                (waitingAction("play", outlook).takeIf { streams } ?: RowAction(
                    key = "play", label = playLabel(started = progress != null, streams), icon = Lucide.Play, onClick = onPlay,
                    progress = progress,
                    remaining = progress?.let { p -> episode.runtimeMinutes?.let { shortTime((it * 60 * (1 - p)).toInt()) } },
                )).copy(onPickStream = onStreams.takeIf { streams && !nothing }),
            )
        } else if (airs != null) {
            add(RowAction("upcoming", upcomingLabel(airs, today), Lucide.Calendar, {}, enabled = false))
        }
        if (api.canWant && episode.filePath == null) {
            add(
                RowAction(
                    key = "want",
                    label = if (wanted) "Wanted" else "Want",
                    icon = if (wanted) Lucide.BookmarkFilled else Lucide.Bookmark,
                    tint = if (wanted) KobappTheme.colors.warn else null,
                    prominent = nothing && !wanted,
                    onClick = {
                        val want = !wanted
                        wanted = want
                        scope.launch { runCatching { api.setEpisodeWanted(id, want, toast) }.onFailure { wanted = !want } }
                    },
                ),
            )
        }
        add(
            RowAction(
                key = "watched",
                label = if (watched) "Mark unwatched" else "Mark watched",
                caption = if (watched) "Watched" else "Mark watched",
                selected = watched,
                icon = if (watched) Lucide.EyeOff else Lucide.Eye,
                onClick = {
                    val mark = !watched
                    watched = mark
                    scope.launch {
                        runCatching { api.setEpisodeWatched(id, mark) }.onSuccess { onWatchedChanged(mark) }.onFailure { watched = !mark }
                    }
                },
            ),
        )
        if (rating != null) add(rateAction(rating))
        add(RowAction("show", "All episodes", Lucide.Tv, onOpenShow))
    }
    DetailActionRow(actions.leadThen(wide, "want", "watched", "show"), accent, wide, modifier)
}
