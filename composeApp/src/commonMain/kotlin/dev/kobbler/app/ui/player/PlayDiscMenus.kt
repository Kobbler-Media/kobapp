package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Plays the movie's disc as a disc player would, from its first screen. */
internal suspend fun GlobalPlayerState.playDiscMenus(player: Player, api: KobblerApi, movie: Movie) {
    if (mediaId == movie.id && discStart == DiscStart.Menus) {
        isFullscreen = true
        return
    }
    if (isActive) {
        reportOnExit(api, player)
        stop(player, api, teardownScope)
    }
    val start = currentCoroutineContext().job
    val subtitle = listOfNotNull(movie.year.takeIf { it > 0 }, movie.duration).joinToString(" • ")
    beginPreparing(
        id = movie.id, newTitle = movie.title, newSubtitle = subtitle,
        newPosterUrl = movie.posterUrl, newBackdropUrl = movie.backdropUrl, newLogoUrl = movie.logoUrl,
        onCancel = { start.cancel(); cancelPreparing() }, stream = false,
    )
    discLoading = true
    try {
        PlaybackTrace.begin("play disc of ${movie.title}")
        val session = api.getMovieStreamSession(movie.id)
            ?: throw IllegalStateException("Server returned no stream for movie ${movie.id}")
        check(session.discPlaylist != null) { "The server has to convert this disc for this device, so its menus can't be played here" }
        load(
            player = player, api = api,
            type = "movie", id = movie.id,
            streamUrl = session.url, newSessionId = session.sessionId,
            newTitle = movie.title, newSubtitle = subtitle,
            newPosterUrl = movie.posterUrl, newBackdropUrl = movie.backdropUrl, newLogoUrl = movie.logoUrl,
            destination = Destination.MovieDetail(movie.id),
            session = session,
            discStart = DiscStart.Menus,
        )
        playUnmuted(player)
    } catch (e: Exception) {
        failWith(e, listOf("Movie: ${movie.title}", "ID: ${movie.id}", "Disc menus"))
    }
}

/** What the server knows of the film's tracks, chapters and black bars is wrong for whatever else the disc plays. */
internal fun KobblerApi.StreamSession.asWholeDisc() = copy(
    discPlaylist = null,
    chapters = emptyList(), skipSegments = emptyList(), thumbnailsUrl = null, picture = null,
    audioTracks = emptyList(), subtitles = emptyList(), selectedAudioIndex = null, selectedSubtitleIndex = null,
)

private const val SameLengthMs = 2_000L

// libVLC names the film's length while it still shows, and times, the last of the menu.
private const val FilmSettlesMs = 15_000L

/** The player does not say which playlist a disc plays, but the film's length gives it away. */
@OptIn(FlowPreview::class)
internal suspend fun GlobalPlayerState.watchDiscForFilm(player: Player): Unit = coroutineScope {
    launch { player.discMenu.collect { discMenu = it } }
    launch { player.pictureShown.collect { if (it) discLoading = false } }
    player.durationMs.collectLatest { lengthMs ->
        discPlaysFilm = false
        val filmMs = ((streamSession?.durationSeconds ?: 0.0) * 1000).toLong()
        if (discStart != DiscStart.Menus || filmMs <= 0 || abs(lengthMs - filmMs) > SameLengthMs) return@collectLatest
        // A menu may be as long as the film.
        player.discMenu.debounce(FilmSettlesMs).first { it != DiscMenu.Showing }
        discPlaysFilm = true
    }
}
