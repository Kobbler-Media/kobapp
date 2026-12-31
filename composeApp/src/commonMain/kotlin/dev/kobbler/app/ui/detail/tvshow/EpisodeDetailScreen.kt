package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.remainingLabel
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.detail.DetailActionRow
import dev.kobbler.app.ui.detail.DetailMeta
import dev.kobbler.app.ui.detail.MovieDetailLayout
import dev.kobbler.app.ui.detail.MyRatingDialog
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.detail.ToastOverlay
import dev.kobbler.app.ui.detail.ToastState
import dev.kobbler.app.ui.detail.episodeTag
import dev.kobbler.app.ui.detail.metaRuntime
import dev.kobbler.app.ui.detail.scoreFacts
import dev.kobbler.app.ui.detail.metaText
import dev.kobbler.app.ui.detail.rateAction
import dev.kobbler.app.ui.detail.rememberMyRating
import dev.kobbler.app.ui.detail.rememberToastState
import dev.kobbler.app.ui.detail.streamsAction
import dev.kobbler.app.ui.detail.waitingAction
import dev.kobbler.app.ui.offline.isAvailableOffline
import dev.kobbler.app.ui.player.StreamOutlook
import dev.kobbler.kobfocus.focusKey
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
    val previous = page.neighbour(-1)
    val next = page.neighbour(1)
    MovieDetailLayout(
        movie = head,
        formFactor = formFactor,
        accent = accent,
        onBack = onBack,
        modifier = modifier,
        heading = "${episodeTag(page.season.number, episode.number)} · ${episode.title}",
        meta = {
            DetailMeta(
                *scoreFacts(page.rating),
                metaText(episode.airDate?.let { airDateLabel(it, today) }, KobappTheme.colors.textHi),
                metaRuntime(episode.duration, KobappTheme.colors.textHi),
            )
        },
        actions = { wide, anchor -> EpisodeActions(page, api, accent, toast, wide, outlook, onPlay, onStreams, onWatchedChanged, onOpenShow, anchor) },
        extras = if (previous == null && next == null) null else {
            { gutter ->
                Row(Modifier.fillMaxWidth().padding(horizontal = gutter - NeighbourInset)) {
                    listOf("Previous episode" to previous, "Next episode" to next).forEach { (label, at) ->
                        if (at != null) NeighbourCard(label, at.first, at.second, accent, onOpenEpisode, Modifier.weight(1f, fill = false))
                    }
                }
            }
        },
        picture = episode.thumbnailUrl?.let { still ->
            { place -> StripedArt(still, accent, place.testTag(EpisodeStillTag).aspectRatio(16f / 9f).clip(KobappTheme.shapes.card)) }
        },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
}

@Composable
private fun EpisodeActions(
    page: EpisodePage,
    api: KobblerApi,
    accent: Color,
    toast: ToastState,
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
    val rating = rememberMyRating(RatedKind.Episode, id, api, toast)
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
                waitingAction("play", outlook).takeIf { streams } ?: RowAction(
                    key = "play", label = playLabel(started = progress != null, streams), icon = Icons.Outlined.PlayArrow, onClick = onPlay,
                    progress = progress,
                    remaining = progress?.let { p -> episode.runtimeMinutes?.let { remainingLabel((it * 60 * (1 - p)).toInt()) } },
                ),
            )
        } else if (airs != null) {
            add(RowAction("upcoming", upcomingLabel(airs, today), Icons.Outlined.Event, {}, enabled = false))
        }
        if (onStreams != null && playable && !nothing) add(streamsAction(tucked = !streams, onStreams))
        if (api.canWant && episode.filePath == null) {
            add(
                RowAction(
                    key = "want",
                    label = if (wanted) "Wanted" else "Want",
                    icon = if (wanted) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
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
                icon = if (watched) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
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
        add(RowAction("show", "All episodes", Icons.Outlined.Tv, onOpenShow))
    }
    if (rating != null) MyRatingDialog(rating, page.episode.title, accent)
    DetailActionRow(actions = actions, accent = accent, wide = wide, modifier = modifier)
}

private val NeighbourInset = 8.dp

@Composable
private fun NeighbourCard(
    label: String,
    season: Season,
    episode: Episode,
    accent: Color,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val id = episode.id ?: return
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    Column(
        modifier
            .widthIn(max = 260.dp)
            .focusKey("episode.$id")
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null) { onOpen(id) }
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, accent)
            .padding(NeighbourInset),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EpisodeThumbnail(episode, accent, colors.elev2, watched = episode.isWatched, airsSoon = false, offline = false, streams = false, width = 244.dp)
        Text(label, style = KobappTheme.type.bodySm, color = colors.textLo)
        Text(
            "${episodeTag(season.number, episode.number)} · ${episode.title}",
            style = KobappTheme.type.body,
            color = colors.textHi,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
