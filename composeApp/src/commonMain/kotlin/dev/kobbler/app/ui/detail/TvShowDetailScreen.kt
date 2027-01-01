package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.ContinueEpisode
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.offline.downloadEpisodes
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.PrefetchToDisk
import dev.kobbler.app.ui.components.rememberArtTone
import dev.kobbler.app.ui.detail.manage.ShowManage
import dev.kobbler.app.ui.detail.tvshow.episodeList
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.offline.episodesPlayableOffline
import dev.kobbler.app.ui.offline.rememberOnline
import dev.kobbler.app.ui.player.KeepAction
import dev.kobbler.app.ui.player.StreamOutlook

@Composable
fun TvShowDetailScreen(
    show: TvShow,
    formFactor: FormFactor,
    onBack: () -> Unit,
    onPlayEpisode: (seasonIdx: Int, episodeIdx: Int, fromStart: Boolean) -> Unit,
    api: KobblerApi? = null,
    modifier: Modifier = Modifier,
    onStreamEpisode: ((seasonIdx: Int, episodeIdx: Int) -> Unit)? = null,
    onStreamEpisodePick: ((seasonIdx: Int, episodeIdx: Int) -> Unit)? = null,
    outlook: StreamOutlook = StreamOutlook.Ready,
    keep: KeepAction? = null,
    initialSeasonId: String? = null,
    onWatchedChanged: (episodeId: String, watched: Boolean) -> Unit = { _, _ -> },
    onEpisodeDetails: ((String) -> Unit)? = null,
) {
    val colors = KobappTheme.colors
    // `show` is a fetched snapshot. Starting a show over moves Resume back to its first
    // episode, which the snapshot cannot know until the next fetch replaces it.
    val onDevice = episodesPlayableOffline()
    val fetched = remember(show, onDevice) { show.resumingAmong(onDevice) }
    var restartFrom by remember(fetched) { mutableStateOf<ContinueEpisode?>(null) }
    val shown = restartFrom?.let { fetched.copy(continueEpisode = it) } ?: fetched
    val accent = colors.accTv
    val offline = LocalOfflineEngine.current
    val toast = rememberToastState()
    // The player opens on the logo; fetched only then, it was the last thing to appear.
    PrefetchToDisk(listOfNotNull(show.logoUrl))

    // The season you are part-way through beats the newest one you own: the action stack
    // offers Resume from it, and the tab strip has to agree with the button next to it.
    val initialSeasonIdx = remember(fetched) {
        fetched.seasons.indexOfFirst { it.id != null && it.id == initialSeasonId }.takeIf { it >= 0 }
            ?: fetched.continueEpisode?.seasonIdx?.takeIf { it in fetched.seasons.indices }
            ?: fetched.seasons.indexOfLast { s -> !s.isSpecials && s.episodes.any { it.filePath != null } }
                .takeIf { it >= 0 }
            ?: 0
    }
    var selectedSeasonIdx by rememberSaveable { mutableStateOf(initialSeasonIdx) }
    // `show` is a fetched snapshot, so marking an episode watched changes nothing it
    // reports — the action that did it stayed on screen offering itself again. One
    // override map per screen keeps the rows, the season action and the header count
    // telling the same story until the next fetch, and no longer: kept for the life of
    // the screen, a reset's overrides hid every episode watched after it.
    val watchedOverrides = remember(fetched) { mutableStateMapOf<String, Boolean>() }
    val currentOnWatchedChanged by rememberUpdatedState(onWatchedChanged)
    // The player's own record of this session outlives the page and outranks the fetch:
    // an episode finished earlier would come back as watched straight after a reset.
    LaunchedEffect(watchedOverrides) {
        var told = emptyMap<String, Boolean>()
        snapshotFlow { watchedOverrides.toMap() }.collect { now ->
            now.forEach { (id, watched) -> if (told[id] != watched) currentOnWatchedChanged(id, watched) }
            told = now
        }
    }
    // Same reason: wanting an episode enqueues a search, so nothing in `show` changes
    // and the action would offer itself again on the very next frame.
    val wantOverrides = remember(fetched.id) { mutableStateMapOf<String, Boolean>() }
    val selectedSeason = shown.seasons.getOrNull(selectedSeasonIdx)
    val onRestarted: (ContinueEpisode?) -> Unit = { point ->
        restartFrom = point
        if (point != null) selectedSeasonIdx = point.seasonIdx
    }

    val online = rememberTitleExtras(api, "tv", shown.tmdbId)
    val rating = rememberMyRating(RatedKind.Show, shown.id, api, toast)
    val want = rememberShowWant(shown, api, toast)
    val kids = rememberShowKidsAccess(shown, api, toast)
    val artTone = rememberArtTone(shown.backdropUrl ?: shown.posterUrl, accent)
    ShowDetailLayout(
        show = shown,
        formFactor = formFactor,
        accent = accent,
        selectedSeasonIdx = selectedSeasonIdx,
        onSeasonSelected = { selectedSeasonIdx = it },
        onBack = onBack,
        modifier = modifier,
        api = api,
        online = online,
        mine = rating,
        watched = shown.regularEpisodes.let { all -> all.isNotEmpty() && all.all { it.isWatchedNow(watchedOverrides) } },
        manage = if (want == null || !rememberOnline()) null else ({
            val wanted = shown.seasons.flatMap { it.episodes }.filter { it.filePath == null && it.isWantedNow(wantOverrides) }
            ShowManage(
                title = shown.title,
                mode = want.mode,
                missing = shown.regularEpisodes.count { it.filePath == null },
                wanted = wanted.size,
                onPickMode = { want.picking = true },
                onWantMissing = want::wantMissing,
                onUnwantAll = { want.unwant(wanted.mapNotNull { it.id }, wantOverrides) },
                kids = kids,
            )
        }),
        actions = { wide, anchor, exitDown ->
            ShowActions(
                show = shown,
                accent = accent,
                selectedSeasonIdx = selectedSeasonIdx,
                api = api,
                watchedOverrides = watchedOverrides,
                wantOverrides = wantOverrides,
                toast = toast,
                rating = rating,
                want = want,
                onPlayEpisode = onPlayEpisode,
                onRestarted = onRestarted,
                wide = wide,
                exitDown = exitDown,
                modifier = anchor,
                keep = keep,
                trailer = online.trailer,
                outlook = outlook,
                onStreamEpisodePick = onStreamEpisodePick,
            )
        },
        seasonMenu = { fallback -> seasonMenu(shown, selectedSeason, api, watchedOverrides, wantOverrides, toast, accent, fallbackFocus = fallback) },
        episodes = { seasonFocus, columns ->
            episodeList(
                season = selectedSeason,
                seasonIdx = selectedSeasonIdx,
                accent = accent,
                artTone = artTone,
                fallbackArt = shown.backdropUrl ?: shown.posterUrl,
                currentEpisodeId = shown.continueEpisode?.episodeId,
                api = api,
                watchedOverrides = watchedOverrides,
                wantOverrides = wantOverrides,
                onPlayEpisode = onPlayEpisode,
                onStreamEpisode = onStreamEpisode,
                onStreamEpisodePick = onStreamEpisodePick,
                columns = columns,
                seasonFocus = seasonFocus,
                onDownload = offline?.let { engine ->
                    { ep -> engine.downloadEpisodes(shown, listOf(ep), fromStream = true) }
                },
                toast = toast,
                onEpisodeDetails = onEpisodeDetails,
            )
        },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
    if (rating != null) MyRatingDialog(rating, shown.title)
    if (want != null) ShowWantDialog(want, accent)
    if (kids != null) KidsAccessDialog(kids, accent)
}

/** Watched state after any change this screen has made since the show was fetched. */
internal fun Episode.isWatchedNow(overrides: Map<String, Boolean>): Boolean =
    id?.let { overrides[it] } ?: isWatched

internal fun Episode.isWantedNow(overrides: Map<String, Boolean>): Boolean =
    id?.let { overrides[it] } ?: isWanted

/** Offline, Resume can only offer an episode this device holds: the one it was on, else the first it has. */
internal fun TvShow.resumingAmong(episodeIds: Set<String>?): TvShow {
    if (episodeIds == null || continueEpisode?.episodeId in episodeIds) return this
    val held = seasons.flatMapIndexed { s, season ->
        season.episodes.mapIndexedNotNull { e, ep -> ep.id?.takeIf { it in episodeIds }?.let { ContinueEpisode(s, e, it) to ep } }
    }
    return copy(continueEpisode = (held.firstOrNull { !it.second.isWatched } ?: held.firstOrNull())?.first)
}
