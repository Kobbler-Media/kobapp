package dev.kobbler.app.ui.detail.actions

import dev.kobbler.app.ui.player.StreamOutlook
import dev.kobbler.app.ui.player.waiting
import dev.kobbler.app.data.Movie
import dev.kobbler.app.ui.detail.actions.MovieAction.*
import dev.kobbler.app.ui.player.resumeSeconds

internal sealed interface MovieAction {
    data class Resume(val positionSeconds: Int) : MovieAction
    data class Waiting(val outlook: StreamOutlook) : MovieAction
    data object Play : MovieAction
    data object WatchAgain : MovieAction
    data object FromStart : MovieAction
    data object DiscMenus : MovieAction
    data object Download : MovieAction
    /** [tucked] into More where there is a file to play instead. */
    data class Streams(val tucked: Boolean = false) : MovieAction
    data class Want(val wanted: Boolean, val prominent: Boolean = false) : MovieAction
    data class SetWatched(val watched: Boolean) : MovieAction
    data object Watchlist : MovieAction
    data object Keep : MovieAction
    data object Kids : MovieAction
    data object Replace : MovieAction
}

internal data class MovieActionState(
    val movie: Movie,
    val canPlayVideo: Boolean = true,
    val canStream: Boolean = false,
    val canPickStream: Boolean = false,
    val outlook: StreamOutlook = StreamOutlook.Ready,
    val offline: Boolean = false,
    val playableOffline: Boolean = false,
    val canDownload: Boolean = false,
    val downloadStarted: Boolean = false,
    val canWant: Boolean = false,
    val canKeep: Boolean = false,
    val canManageKids: Boolean = false,
    val canReplace: Boolean = false,
    val hasDiscMenus: Boolean = false,
)

internal fun movieActions(state: MovieActionState): List<MovieAction> = with(state) {
    val hasFile = movie.filePath != null
    val canPlay = canPlayVideo && (if (offline) playableOffline else hasFile || canStream)
    val resumeAt = movie.resumeSeconds
    val waiting = canPlay && !hasFile && !playableOffline && outlook.waiting
    val nothing = waiting && outlook == StreamOutlook.None
    val wantable = !offline && canWant && !hasFile
    buildList {
        if (canPlay) {
            add(
                when {
                    waiting -> Waiting(outlook)
                    resumeAt != null -> Resume(resumeAt)
                    movie.isWatched -> WatchAgain
                    else -> Play
                },
            )
        }
        if (canPickStream && !offline && !nothing && !hasFile) add(Streams())
        if (wantable) add(Want(movie.isWanted, prominent = nothing && !movie.isWanted))
        if (!offline) add(Watchlist)
        if (canPlay) {
            if (!offline) add(SetWatched(!movie.isWatched))
            if (resumeAt != null && !nothing) add(FromStart)
            if (hasDiscMenus && !offline) add(DiscMenus)
        }
        if (canDownload && (hasFile || canStream) && canPlayVideo && (!offline || downloadStarted)) add(Download)
        if (offline) return@buildList
        if (canPickStream && hasFile) add(Streams(tucked = true))
        if (canKeep) add(Keep)
        if (canManageKids) add(Kids)
        if (canReplace && hasFile) add(Replace)
    }
}
