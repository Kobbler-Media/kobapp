package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.StreamTarget
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.CardAction
import dev.kobbler.app.ui.detail.manage.ShowManage
import dev.kobbler.app.ui.detail.manage.TitleManage
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.WarmStream
import dev.kobbler.app.ui.player.rememberedAudioTitle
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DiscoverDetailScreen(
    detail: DiscoverDetail,
    api: KobblerApi,
    formFactor: FormFactor,
    player: Player?,
    gps: GlobalPlayerState,
    onBack: () -> Unit,
    onViewInLibrary: (mediaType: String, libraryId: String) -> Unit,
    modifier: Modifier = Modifier,
    refusals: List<CardAction> = emptyList(),
    onViewSeason: (showId: String, seasonId: String) -> Unit = { showId, _ -> onViewInLibrary("tv", showId) },
) {
    val colors = KobappTheme.colors
    val accent = when (detail.mediaType) {
        "tv" -> colors.accTv
        "movie" -> colors.accMovies
        "book" -> colors.accBooks
        else -> colors.accWanted
    }
    var currentDetail by remember(detail) { mutableStateOf(detail) }
    var wantLoading by remember { mutableStateOf(false) }
    var listLoading by remember { mutableStateOf(false) }
    var showWantPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val toast = rememberToastState()

    // Route on libraryId, not isInLibrary: a wanted title with nothing downloaded has a
    // library row but no files, and the nav layer already sends it there. Keyed on the
    // current one rather than the fetched one so a want lands on the same page — the
    // button that did it is replaced by a status pill nothing can focus, which on a
    // remote leaves the page dead.
    LaunchedEffect(currentDetail.libraryId) {
        currentDetail.libraryId?.let { onViewInLibrary(currentDetail.mediaType, it) }
    }
    if (detail.libraryId != null) return

    val library = rememberDiscoverLibrary(currentDetail, api, toast) { id, seasonId ->
        if (seasonId != null) onViewSeason(id, seasonId) else onViewInLibrary(currentDetail.mediaType, id)
    }
    val online = rememberTitleExtras(api, currentDetail.mediaType, currentDetail.tmdbId)
    val canStreamMedia = api.canStream && supportsVideoPlayback &&
        currentDetail.mediaType in listOf("movie", "tv")
    val streams = rememberDiscoverStreams(currentDetail, api, gps, player, onViewInLibrary)

    LaunchedEffect(currentDetail.providerId) {
        if (canStreamMedia && currentDetail.mediaType == "movie") streams.prefetch(null)
    }
    if (currentDetail.mediaType == "movie") {
        WarmStream(gps, api, StreamTarget.discover(currentDetail, null, currentDetail.rememberedAudioTitle(null)).takeIf { canStreamMedia && player != null })
    }

    // A show is asked for the same way as one already in the library: how much of it to
    // want is the question, and "new episodes only" — which collects nothing that has
    // already aired — was the only answer this page could give.
    val onWant: (String) -> Unit = { autoWantMode ->
        wantLoading = true
        showWantPicker = false
        scope.launch {
            try {
                val newId = when (currentDetail.mediaType) {
                    "movie" -> api.wantMovie(currentDetail)
                    "tv" -> api.wantTvShow(currentDetail, autoWantMode)
                    "book" -> api.wantBook(currentDetail)
                    else -> null
                }
                if (newId != null) {
                    currentDetail = currentDetail.copy(libraryId = newId, wantStatus = "wanted")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast.show("Could not want it")
            } finally {
                wantLoading = false
            }
        }
    }

    val onWantSeason: (Int) -> Unit = { season ->
        wantLoading = true
        scope.launch {
            try {
                val showId = api.wantDiscoverSeason(currentDetail, season)
                currentDetail = currentDetail.copy(libraryId = showId, wantStatus = "wanted")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast.show("Could not want that season")
            } finally {
                wantLoading = false
            }
        }
    }

    // Lands on the library page like a want does, where the list toggle already shows it.
    val onAddToList: () -> Unit = {
        listLoading = true
        scope.launch {
            try {
                val id = api.addDiscoverToWatchlist(currentDetail)
                currentDetail = currentDetail.copy(libraryId = id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast.show("Could not add it to your watchlist")
            } finally {
                listLoading = false
            }
        }
    }

    // A show is a question — how much of it — and everything else is a single answer.
    val onWantPressed: () -> Unit = {
        if (currentDetail.mediaType == "tv") showWantPicker = true else onWant("new_only")
    }

    val actions: @Composable (Boolean, Modifier, FocusRequester?, DiscoverStreamAction?) -> Unit = { wide, anchor, exitDown, stream ->
        DiscoverActions(
            detail = currentDetail,
            accent = accent,
            stream = stream,
            wantLoading = wantLoading,
            showWant = api.canWant,
            onWant = onWantPressed,
            listLoading = listLoading,
            onAddToList = onAddToList.takeIf { api.canWant && currentDetail.mediaType in listOf("movie", "tv") },
            wide = wide,
            exitDown = exitDown,
            modifier = anchor,
            refusals = refusals,
            library = library,
            trailer = online.trailer,
        )
    }

    val manage: (@Composable () -> Unit)? = library?.let {
        { TitleManage(hasFile = false, wanted = false, onWant = { onWantPressed() }, kids = it.kids, replace = null, files = Async.Ready(emptyList())) }
    }
    val release = releaseLine(currentDetail.releaseDates, currentDetail.releaseDate, localToday())
    Box(modifier.fillMaxSize()) {
        when (currentDetail.mediaType) {
            "tv" -> DiscoverShowPage(
                detail = currentDetail,
                api = api,
                formFactor = formFactor,
                accent = accent,
                onBack = onBack,
                onStreamEpisode = if (canStreamMedia) { ref -> streams.play(ref) } else null,
                onStreamEpisodePick = if (canStreamMedia) { ref -> streams.pick(ref) } else null,
                online = online,
                onWantSeason = onWantSeason.takeIf { api.canWant },
                library = library,
                toast = toast,
                manage = library?.let {
                    {
                        ShowManage(
                            title = currentDetail.title,
                            mode = "none",
                            missing = currentDetail.seasons.filter { s -> s.seasonNumber > 0 }.sumOf { s -> s.episodeCount ?: 0 },
                            wanted = 0,
                            onPickMode = onWantPressed,
                            onWantMissing = it::wantMissing,
                            onUnwantAll = {},
                            kids = it.kids,
                        )
                    }
                },
                actions = { wide, anchor, exitDown, target ->
                    LaunchedEffect(target) { if (canStreamMedia && target != null) streams.prefetch(target) }
                    WarmStream(gps, api, target?.takeIf { canStreamMedia && player != null }?.let { StreamTarget.discover(currentDetail, it, currentDetail.rememberedAudioTitle(it)) })
                    val stream = target?.takeIf { canStreamMedia }?.let {
                        DiscoverStreamAction(episodeTag(it.season, it.episode), streams.outlook(it), { streams.play(it) }, { streams.pick(it) })
                    }
                    actions(wide, anchor, exitDown, stream)
                },
                modifier = Modifier.focusInert(streams.showOptions),
            )
            "movie" -> MovieDetailLayout(
                movie = currentDetail.asMovie(),
                formFactor = formFactor,
                accent = accent,
                onBack = onBack,
                actions = { wide, anchor ->
                    val stream = if (canStreamMedia) DiscoverStreamAction(null, streams.outlook(null), { streams.play(null) }, { streams.pick(null) }) else null
                    actions(wide, anchor, null, stream)
                },
                facts = { MovieFacts(currentDetail.asMovie(), online.scores, library?.rating, release) },
                lines = movieFacts(currentDetail.asMovie()),
                manage = manage,
                extras = { gutter -> ExtraRails(online, api, gutter) },
                modifier = Modifier.focusInert(streams.showOptions),
            )
            else -> BookDetailLayout(
                book = currentDetail.asBook(),
                formFactor = formFactor,
                accent = accent,
                onBack = onBack,
                actions = { wide, anchor -> actions(wide, anchor, null, null) },
                manage = manage,
                release = currentDetail.releaseDate?.takeIf { it > localToday() }?.let { releaseLine(null, it, localToday()) },
            )
        }

        if (showWantPicker) {
            WantShowDialog(
                currentMode = "none",
                accent = accent,
                onDismiss = { showWantPicker = false },
                onPickMode = onWant,
                onWantMissingOnce = {
                    showWantPicker = false
                    library?.wantMissing()
                },
            )
        }

        if (library != null) {
            MyRatingDialog(library.rating, currentDetail.title)
            library.kids?.let { KidsAccessDialog(it, accent) }
            ShelfDialog(library.shelf, accent)
        }

        if (currentDetail.mediaType != "tv") ToastOverlay(toast, Modifier.align(Alignment.BottomCenter))

        if (streams.showOptions) {
            StreamOptionsOverlay(
                options = streams.result?.options ?: emptyList(),
                errors = streams.result?.errors ?: emptyList(),
                loading = streams.result == null,
                onSelect = streams::playPicked,
                onDismiss = { streams.showOptions = false },
                another = streams.result?.options.orEmpty().any(gps.attempts::isDead),
                onReports = streams::report,
            )
        }
    }
}
