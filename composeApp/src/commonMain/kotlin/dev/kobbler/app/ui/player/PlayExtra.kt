package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.MovieExtra
import dev.kobbler.app.ui.detail.extraKindLabel
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.Player

/** Plays a title from the movie's disc besides its film, from the top and without touching the film's place. */
internal suspend fun GlobalPlayerState.playExtra(player: Player, api: KobblerApi, movie: Movie, extra: MovieExtra) {
    try {
        PlaybackTrace.begin("play extra ${extra.discPlaylist} of ${movie.title}")
        isFullscreen = true
        val session = api.getMovieStreamSession(movie.id, discPlaylist = extra.discPlaylist)
            ?: throw IllegalStateException("Server returned no stream for extra ${extra.discPlaylist} of movie ${movie.id}")
        load(
            player = player, api = api,
            type = "movie", id = movie.id,
            streamUrl = session.url, newSessionId = session.sessionId,
            newTitle = extra.name ?: extraKindLabel(extra.kind),
            newSubtitle = movie.title,
            newPosterUrl = movie.posterUrl, newLogoUrl = null,
            destination = Destination.MovieDetail(movie.id),
            session = session,
            discStart = DiscStart.Title(extra.discPlaylist),
        )
        playUnmuted(player)
    } catch (e: Exception) {
        failWith(e, listOf("Movie: ${movie.title}", "ID: ${movie.id}", "Disc playlist: ${extra.discPlaylist}"))
    }
}
