package dev.kobbler.app.ui.detail.actions

import dev.kobbler.app.data.Movie
import dev.kobbler.app.ui.detail.actions.MovieAction.DiscMenus
import dev.kobbler.app.ui.detail.actions.MovieAction.Download
import dev.kobbler.app.ui.detail.actions.MovieAction.FromStart
import dev.kobbler.app.ui.detail.actions.MovieAction.Keep
import dev.kobbler.app.ui.detail.actions.MovieAction.Play
import dev.kobbler.app.ui.detail.actions.MovieAction.Resume
import dev.kobbler.app.ui.detail.actions.MovieAction.SetWatched
import dev.kobbler.app.ui.detail.actions.MovieAction.Waiting
import dev.kobbler.app.ui.detail.actions.MovieAction.Want
import dev.kobbler.app.ui.detail.actions.MovieAction.WatchAgain
import dev.kobbler.app.ui.detail.actions.MovieAction.Watchlist
import dev.kobbler.app.ui.player.StreamOutlook
import kotlin.test.Test
import kotlin.test.assertEquals

class MovieActionPlanTest {

    private val movie = Movie(id = "m", title = "Movie", year = 2026, posterUrl = "", filePath = "/m.mkv", runtimeMinutes = 100)
    private val online = MovieActionState(movie = movie, canDownload = true, canWant = true)

    private val streamed = online.copy(movie = movie.copy(filePath = null), canStream = true, canPickStream = true)

    private data class Case(val name: String, val state: MovieActionState, val expected: List<MovieAction>)

    private val cases = listOf(
        Case("unstarted plays", online, listOf(Play, Watchlist, SetWatched(true), Download)),
        Case(
            "in progress resumes, then restarts",
            online.copy(movie = movie.copy(watchPositionSeconds = 600)),
            listOf(Resume(600), Watchlist, SetWatched(true), FromStart, Download),
        ),
        Case(
            "watched is watched again",
            online.copy(movie = movie.copy(isWatched = true, watchPositionSeconds = 5_900)),
            listOf(WatchAgain, Watchlist, SetWatched(false), Download),
        ),
        Case(
            "no file and no stream can only be wanted",
            online.copy(movie = movie.copy(filePath = null)),
            listOf(Want(wanted = false), Watchlist),
        ),
        Case(
            "a wanted movie keeps its button, now showing it wanted",
            online.copy(movie = movie.copy(filePath = null, wantStatus = "wanted")),
            listOf(Want(wanted = true), Watchlist),
        ),
        Case(
            "no file but a stream plays it",
            online.copy(movie = movie.copy(filePath = null), canStream = true, canPickStream = true),
            listOf(Play, Want(wanted = false), Watchlist, SetWatched(true), Download),
        ),
        Case(
            "while streams are looked for, the lead waits",
            streamed.copy(outlook = StreamOutlook.Finding),
            listOf(Waiting(StreamOutlook.Finding), Want(wanted = false), Watchlist, SetWatched(true), Download),
        ),
        Case(
            "with no streams there is nothing to restart, and Want stands out",
            streamed.copy(movie = streamed.movie.copy(watchPositionSeconds = 600), outlook = StreamOutlook.None),
            listOf(Waiting(StreamOutlook.None), Want(wanted = false, prominent = true), Watchlist, SetWatched(true), Download),
        ),
        Case(
            "with no streams, one already wanted has nothing to stand out",
            streamed.copy(movie = streamed.movie.copy(wantStatus = "wanted"), outlook = StreamOutlook.None),
            listOf(Waiting(StreamOutlook.None), Want(wanted = true), Watchlist, SetWatched(true), Download),
        ),
        Case(
            "a search that failed leaves Stream to ask again",
            streamed.copy(outlook = StreamOutlook.Failed),
            listOf(Play, Want(wanted = false), Watchlist, SetWatched(true), Download),
        ),
        Case("a file does not wait on streams", online.copy(outlook = StreamOutlook.Finding), listOf(Play, Watchlist, SetWatched(true), Download)),
        Case("a disc plays with its menus too", online.copy(hasDiscMenus = true), listOf(Play, Watchlist, SetWatched(true), DiscMenus, Download)),
        Case("a downloaded film has left its disc behind", online.copy(hasDiscMenus = true, offline = true, playableOffline = true, downloadStarted = true), listOf(Play, Download)),
        Case("not downloadable offers no download", online.copy(canDownload = false), listOf(Play, Watchlist, SetWatched(true))),
        Case(
            "no video playback offers nothing to play or download",
            online.copy(canPlayVideo = false),
            listOf(Watchlist),
        ),
        Case(
            "offline with the download plays it and manages the download",
            online.copy(offline = true, playableOffline = true, downloadStarted = true),
            listOf(Play, Download),
        ),
        Case(
            "offline mid-download only shows the download",
            online.copy(offline = true, downloadStarted = true),
            listOf(Download),
        ),
        Case("offline without a download offers nothing", online.copy(offline = true), emptyList()),
        Case(
            "a viewer who cannot want still keeps a list",
            online.copy(canWant = false, movie = movie.copy(filePath = null)),
            listOf(Watchlist),
        ),
        Case(
            "keep comes last",
            online.copy(canKeep = true),
            listOf(Play, Watchlist, SetWatched(true), Download, Keep),
        ),
    )

    @Test
    fun `actions per state`() {
        for (case in cases) assertEquals(case.expected, movieActions(case.state), case.name)
    }

    @Test
    fun `the list of streams is offered only while a stream is what would play`() {
        val cases = listOf(
            "ready" to streamed to true,
            "still looking" to streamed.copy(outlook = StreamOutlook.Finding) to true,
            "none" to streamed.copy(outlook = StreamOutlook.None) to false,
            "a file" to online.copy(canPickStream = true, canStream = true) to false,
            "a saved copy" to streamed.copy(playableOffline = true) to false,
            "offline" to streamed.copy(offline = true) to false,
            "nothing to pick with" to streamed.copy(canPickStream = false) to false,
        )
        for ((case, expected) in cases) assertEquals(expected, offersStreams(case.second), case.first)
    }
}
