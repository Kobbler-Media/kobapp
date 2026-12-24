package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.flow.combine
import kotlin.math.abs

/** Only a disc image reaches a player whole: the server hands out a disc folder title by title. */
internal val Movie.isDiscImage: Boolean get() = filePath?.endsWith(".iso", ignoreCase = true) == true

/** Plays the movie's disc as a disc player would, from its first screen. */
internal suspend fun GlobalPlayerState.playDiscMenus(player: Player, api: KobblerApi, movie: Movie) {
    if (mediaId == movie.id && discStart == DiscStart.Menus) {
        isFullscreen = true
        return
    }
    try {
        PlaybackTrace.begin("play disc of ${movie.title}")
        isFullscreen = true
        val session = api.getMovieStreamSession(movie.id)
            ?: throw IllegalStateException("Server returned no stream for movie ${movie.id}")
        check(session.discPlaylist != null) { "The server sends this disc title by title, so its menus can't be played" }
        load(
            player = player, api = api,
            type = "movie", id = movie.id,
            streamUrl = session.url, newSessionId = session.sessionId,
            newTitle = movie.title, newSubtitle = "Disc menu",
            newPosterUrl = movie.posterUrl, newLogoUrl = movie.logoUrl,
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

/** libVLC does not say which playlist a disc plays, but the film's length gives it away. */
internal suspend fun GlobalPlayerState.watchDiscForFilm(player: Player) =
    combine(player.discMenu, player.durationMs) { menu, lengthMs -> menu to lengthMs }.collect { (menu, lengthMs) ->
        val filmMs = ((streamSession?.durationSeconds ?: 0.0) * 1000).toLong()
        discPlaysFilm = discStart == DiscStart.Menus && filmMs > 0 && abs(lengthMs - filmMs) <= SameLengthMs
        discMenu = menu
    }
