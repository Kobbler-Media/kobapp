package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.data.StreamSearchResult
import dev.kobbler.app.data.StreamTarget
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.data.indexOfEpisode
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineException
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.ui.detail.TvShowDetailScreen
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@Composable
fun InlineTvPlayer(
    show: TvShow,
    api: KobblerApi,
    formFactor: FormFactor,
    player: Player?,
    gps: GlobalPlayerState,
    autoPlay: Boolean = false,
    initialSeasonId: String? = null,
    onBack: () -> Unit,
    onEpisodeDetails: ((String) -> Unit)? = null,
) = ShowPlayer(show, api, player, gps, autoPlay) { playback ->
    TvShowDetailScreen(
        show = playback.show,
        formFactor = formFactor,
        initialSeasonId = initialSeasonId,
        onWatchedChanged = { id, watched -> gps.noteWatched(id, watched) },
        onBack = onBack,
        api = api,
        onPlayEpisode = playback.play,
        onEpisodeDetails = onEpisodeDetails,
        keep = playback.keep,
        outlook = playback.outlook,
        onStreamEpisode = playback.stream,
        onStreamEpisodePick = playback.pickStream?.let { pick ->
            { sIdx, eIdx -> show.seasons.getOrNull(sIdx)?.episodes?.getOrNull(eIdx)?.id?.let { pick(it) } }
        },
    )
}

/** How a page under [ShowPlayer] plays the show's episodes. [show] carries what this device has watched since it was fetched. */
internal class ShowPlayback(
    val show: TvShow,
    /** Of the episode the show continues from. */
    val outlook: StreamOutlook,
    val keep: KeepAction?,
    val play: (seasonIdx: Int, episodeIdx: Int, fromStart: Boolean) -> Unit,
    val stream: ((seasonIdx: Int, episodeIdx: Int) -> Unit)?,
    val pickStream: ((episodeId: String) -> Unit)?,
)

@Composable
internal fun ShowPlayer(
    show: TvShow,
    api: KobblerApi,
    player: Player?,
    gps: GlobalPlayerState,
    autoPlay: Boolean,
    page: @Composable (ShowPlayback) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Cleared once the player has it: the player closes the session it plays on the way out.
    var warmSession by remember { mutableStateOf<KobblerApi.StreamSession?>(null) }
    var prefetchedEpisodeId by remember { mutableStateOf<String?>(null) }

    // The prewarmed session is a real one on the server, held for a press that may be a
    // long time coming. Asking is the touch that keeps it, and how we learn it has gone.
    KeepSessionWarm(api, warmSession?.sessionId.takeIf { gps.mediaId == null }) {
        warmSession = null
        prefetchedEpisodeId = null
    }

    val finder = remember(show.id) { StreamFinder<String>(scope) { api.streamSearch(episodeId = it) } }
    var cachingProviderId by remember { mutableStateOf<String?>(null) }
    var cachingTorrentId by remember { mutableStateOf<String?>(null) }
    var cachingOption by remember { mutableStateOf<StreamOption?>(null) }
    var cachingWalk by remember { mutableStateOf<DebridPlayback?>(null) }
    var streamWalk by remember { mutableStateOf<DebridPlayback?>(null) }
    var streamingEpisodeId by remember { mutableStateOf<String?>(null) }
    var streamingSeasonIdx by remember { mutableIntStateOf(0) }
    var streamingEpisodeIdx by remember { mutableIntStateOf(0) }
    // Carried to the caching poll, which resolves long after the press that asked for it.
    var streamFromStart by remember { mutableStateOf(false) }

    val cancelCaching: () -> Unit = {
        // The download may be over and the copy being opened, which this ends too.
        streamWalk?.abandon()
        cachingProviderId = null
        cachingTorrentId = null
        cachingOption = null
        cachingWalk = null
    }
    suspend fun episodeStreams(episodeId: String): StreamSearchResult = finder.find(episodeId).await()

    lateinit var pickEpisodeStream: (episodeId: String) -> Unit
    val chooseRelease: () -> Unit = {
        streamingEpisodeId?.let { pickEpisodeStream(it) }
    }
    val startCaching: (DebridPlayback, WalkResult.Caching) -> Unit = { walk, c ->
        cachingProviderId = c.providerId
        cachingTorrentId = c.torrentId
        cachingOption = c.option
        cachingWalk = walk
        streamWalk = walk
        gps.beginCachingPreparation(onCancel = cancelCaching, onChooseRelease = chooseRelease)
    }

    pickEpisodeStream = { episodeId ->
        show.seasons.indexOfEpisode(episodeId)?.let { (sIdx, eIdx) ->
            val season = show.seasons[sIdx]
            val episode = season.episodes[eIdx]
            gps.pickStream(
                scope,
                player,
                streamedEpisode(show, season, episode, episodeId),
                search = { episodeStreams(episodeId) },
                play = { option ->
                    streamFromStart = false
                    streamingEpisodeId = episodeId
                    streamingSeasonIdx = sIdx
                    streamingEpisodeIdx = eIdx
                    tryPlayTvWithFallback(
                        api = api, player = player, gps = gps, show = show,
                        episodeId = episodeId, seasonIdx = sIdx, episodeIdx = eIdx,
                        search = { episodeStreams(episodeId) },
                        picked = option,
                        resumeSec = gps.switchFromSec(player, episodeId) ?: api.getEpisodeProgress(episodeId) ?: 0,
                        onCaching = startCaching,
                    )
                },
            )
        }
    }

    // A cold start can have the page up before the player is built.
    val builtPlayer by rememberUpdatedState(player)
    LaunchedEffect(show.id) {
        if (!supportsVideoPlayback) {
            gps.cancelPreparing()
            return@LaunchedEffect
        }
        val player = snapshotFlow { builtPlayer }.filterNotNull().first()
        // mediaId, not isActive: a player shell raised for this navigation is waiting on
        // exactly the load below, and must not be mistaken for one already playing.
        if (gps.mediaId != null) return@LaunchedEffect

        // The position on `show` is from a cached payload — wherever this device last saw
        // the episode — so it only seeds the rebase; the server says where to resume.
        val (episodeId, cachedSec) = show.continueEpisode?.let { it.episodeId to it.positionSeconds }
            ?: show.unstartedFirstEpisode()?.let { it to 0 }
            ?: run {
                gps.cancelPreparing()
                return@LaunchedEffect
            }

        if (autoPlay) PlaybackTrace.begin("play episode $episodeId (autoplay)")
        if (autoPlay && api.canStream && findEpisode(show, episodeId).second?.filePath == null) {
            val start = currentCoroutineContext().job
            gps.markStreamStart()
            gps.takeOverShell({ pickEpisodeStream(episodeId) }) { start.cancel() }
        }
        try {
            val start = startPlayback(api, "episode", episodeId, cachedSec, audioTitle = rememberedAudioTitle("episode", episodeId, show.id))
            val session = start?.session
            if (start != null && session != null) {
                prefetchedEpisodeId = episodeId
                warmSession = session
                val (seasonObj, episode) = findEpisode(show, episodeId)
                // Only when the player is on its way to the screen — see the same guard in
                // InlineMoviePlayer. Opening the stream picks the decoder, and it needs a
                // surface to pick a hardware one.
                if (!autoPlay) return@LaunchedEffect
                warmSession = null
                gps.isFullscreen = true
                gps.loadEpisode(
                    player = player, api = api, show = show,
                    episodeId = episodeId, season = seasonObj, episode = episode,
                    streamUrl = session.url, sessionId = session.sessionId,
                    seekToSec = start.seekToSec,
                    session = session,
                )
                gps.playUnmuted(player)
            } else if (api.canStream && autoPlay) {
                val match = show.seasons.indexOfEpisode(episodeId)
                if (match != null) {
                    streamingEpisodeId = episodeId
                    streamingSeasonIdx = match.first
                    streamingEpisodeIdx = match.second
                }
                tryPlayTvWithFallback(
                    api = api, player = player, gps = gps, show = show,
                    episodeId = episodeId, seasonIdx = streamingSeasonIdx, episodeIdx = streamingEpisodeIdx,
                    search = { episodeStreams(episodeId) }, picked = null,
                    resumeSec = api.getEpisodeProgress(episodeId) ?: cachedSec,
                    onCaching = startCaching,
                    claim = { gps.instant.claim(api, StreamTarget.episode(episodeId)) },
                )
            }
        } catch (_: Exception) {
        } finally {
            // Nothing to hand the shell: take it back down rather than leave a spinner.
            gps.lowerIdleShell()
        }
    }

    // A stop clears the switch, and the next play from this screen has to put it back.
    LaunchedEffect(show.id, gps.mediaId) {
        gps.onSwitchStream = gps.mediaId?.let { playing -> { pickEpisodeStream(playing) } }
    }

    DisposableEffect(show.id) {
        onDispose {
            gps.streamPicker = null
            if (gps.mediaId == prefetchedEpisodeId || gps.mediaId == streamingEpisodeId) {
                gps.onSwitchStream = null
            }
        }
    }

    LaunchedEffect(cachingProviderId, cachingTorrentId) {
        val pid = cachingProviderId ?: return@LaunchedEffect
        val tid = cachingTorrentId ?: return@LaunchedEffect
        val opt = cachingOption ?: return@LaunchedEffect
        val walk = cachingWalk ?: return@LaunchedEffect
        val epId = streamingEpisodeId ?: return@LaunchedEffect
        val failure = gps.awaitDebridCache(api, pid, tid, opt.debridProvider)
        cachingProviderId = null; cachingTorrentId = null; cachingOption = null; cachingWalk = null
        if (failure != null) {
            walk.giveUp(failure)
            return@LaunchedEffect
        }
        gps.cachingDone()
        val fromStart = streamFromStart
        walk.resumeCached(opt) { if (fromStart) 0 else (api.getEpisodeProgress(epId) ?: 0) }
    }

    DisposableEffect(show.id) {
        onDispose {
            val weOwnPlayer = gps.mediaId == prefetchedEpisodeId
            if (weOwnPlayer && !gps.isFullscreen && !gps.isMiniPlayer) {
                player?.let { gps.stop(it, api, gps.teardownScope) }
            } else if (!weOwnPlayer) {
                warmSession?.let { gps.teardownScope.launch { api.closeSession(it.sessionId) } }
            }
        }
    }

    DisposableEffect(show) {
        gps.onFinished = onEpisodeFinishedHandler(
            scope = scope, api = api, player = player, gps = gps, show = show,
            onStartCaching = { walk, c, sIdx, eIdx, epId ->
                cachingProviderId = c.providerId; cachingTorrentId = c.torrentId; cachingOption = c.option
                cachingWalk = walk
                streamWalk = walk
                streamingEpisodeId = epId; streamingSeasonIdx = sIdx; streamingEpisodeIdx = eIdx
                gps.beginCachingPreparation(onCancel = cancelCaching, onChooseRelease = chooseRelease)
            },
            choose = pickEpisodeStream,
        )
        onDispose { gps.onFinished = null }
    }

    val today = remember { localToday() }
    val streamed = show.continueEpisode?.episodeId?.takeIf { id ->
        val episode = findEpisode(show, id).second
        api.canStream && supportsVideoPlayback && episode?.filePath == null && episode?.airDate?.let { it > today } != true
    }
    var onDisk by remember(streamed) { mutableStateOf(false) }
    val open = gps.mediaId == streamed
    LaunchedEffect(streamed, open) {
        if (streamed == null || open) return@LaunchedEffect
        onDisk = api.localStreamOption("episode", streamed)?.takeUnless(gps.attempts::isDead) != null
        if (!onDisk) finder.find(streamed)
    }

    WarmStream(
        gps, api,
        target = show.instantTarget()?.takeIf { player != null && streamed != null },
        startTime = show.continueEpisode?.positionSeconds,
    )

    // The next episode is asked for well before the credits, so autoplay or a skip onto it
    // claims a stream the server already has open rather than starting a search.
    // Keyed on the target, not the playback: a refresh that brings the next episode's file
    // in ends the warm and releases whatever was already held.
    val nextWarm = nextEpisodeWarmTarget(show, gps.mediaId)?.takeIf { gps.isDebrid && api.canStream }
    LaunchedEffect(nextWarm) {
        val target = nextWarm ?: return@LaunchedEffect
        if (player == null) return@LaunchedEffect
        combine(player.currentMs, player.durationMs) { pos, dur ->
            nextEpisodeDue(gps.timeline.toAbsoluteMs(pos), gps.timeline.absoluteDurationMs(dur))
        }.first { it }
        gps.instant.keepWarm(api, target, startTime = { null }, busy = { false }, settleMs = 0)
    }

    // Recomputed as playback moves so the controls can hide a step that has nowhere to
    // go — the first and last episode of a show each lose one.
    DisposableEffect(gps.mediaId, show) {
        val startCachingAt = { walk: DebridPlayback, c: WalkResult.Caching, sIdx: Int, eIdx: Int, epId: String ->
            cachingProviderId = c.providerId; cachingTorrentId = c.torrentId; cachingOption = c.option
            cachingWalk = walk
            streamWalk = walk
            streamingEpisodeId = epId; streamingSeasonIdx = sIdx; streamingEpisodeIdx = eIdx
            gps.beginCachingPreparation(onCancel = cancelCaching, onChooseRelease = chooseRelease)
        }
        gps.onSkipNext = followingEpisode(show, gps.mediaId)?.let { target ->
            { playNeighbourEpisode(scope, api, player, gps, show, target, startCachingAt, pickEpisodeStream) }
        }
        gps.onSkipPrevious = neighbourEpisode(show, gps.mediaId, -1)?.let { target ->
            { playNeighbourEpisode(scope, api, player, gps, show, target, startCachingAt, pickEpisodeStream) }
        }
        // Cross-device handoff: another device is further into this show. The switch
        // resumes from the server's saved position, which is that device's.
        gps.onPlayEpisode = { epId ->
            episodeById(show, epId)?.let { target ->
                playNeighbourEpisode(scope, api, player, gps, show, target, startCachingAt, pickEpisodeStream)
            }
        }
        gps.episodeShow = show
        onDispose {
            gps.onSkipNext = null
            gps.onSkipPrevious = null
            gps.onPlayEpisode = null
            gps.episodeShow = null
        }
    }

    fun autoPlayDebridEpisode(sIdx: Int, eIdx: Int, fromStart: Boolean = false) {
        val season = show.seasons.getOrNull(sIdx) ?: return
        val episode = season.episodes.getOrNull(eIdx) ?: return
        val episodeId = episode.id ?: return
        if (player == null) return
        gps.startedOver = episodeId.takeIf { fromStart }
        streamFromStart = fromStart
        streamingEpisodeId = episodeId
        streamingSeasonIdx = sIdx
        streamingEpisodeIdx = eIdx

        gps.startStream(scope, player, streamedEpisode(show, season, episode, episodeId), choose = { pickEpisodeStream(episodeId) }) {
            tryPlayTvWithFallback(
                api = api, player = player, gps = gps, show = show,
                episodeId = episodeId, seasonIdx = sIdx, episodeIdx = eIdx,
                search = { episodeStreams(episodeId) }, picked = null,
                resumeSec = if (fromStart) 0 else (api.getEpisodeProgress(episodeId) ?: 0),
                onCaching = startCaching,
                claim = { gps.instant.claim(api, StreamTarget.episode(episodeId)) },
            )
        }
    }

    val streamedEpisodeIds = remember(show) {
        show.seasons.flatMap { it.episodes }.filter { it.filePath == null }.mapNotNull { it.id }.toSet()
    }

    val play: (Int, Int, Boolean) -> Unit = play@{ sIdx, eIdx, fromStart ->
        if (player == null) return@play
        val episode = show.seasons.getOrNull(sIdx)?.episodes?.getOrNull(eIdx) ?: return@play
        val episodeId = episode.id ?: return@play
        val season = show.seasons[sIdx]
        gps.startedOver = episodeId.takeIf { fromStart }
        // Same as a movie: a session asked for an episode with no file only answers
        // that there is none, and the player sat black and shell-less meanwhile.
        // One the page already holds is of a copy saved on this device.
        val saved = warmSession != null && prefetchedEpisodeId == episodeId
        if (episode.filePath == null && api.canStream && !saved && gps.mediaId != episodeId) {
            autoPlayDebridEpisode(sIdx, eIdx, fromStart)
            return@play
        }

        scope.launch {
            try {
                if (gps.mediaId == episodeId && !fromStart) {
                    PlaybackTrace.begin("play episode $episodeId (prewarmed)")
                    gps.playUnmuted(player)
                    gps.isFullscreen = true
                } else {
                    PlaybackTrace.begin("play episode $episodeId (cold)")
                    gps.isFullscreen = true
                    val warm = warmSession.takeIf { gps.mediaId == null && prefetchedEpisodeId == episodeId }
                    val spent = listOfNotNull(gps.sessionId.takeIf { gps.mediaId != null }, warmSession?.sessionId)
                    warmSession = null

                    val start = startPlayback(
                        api, "episode", episodeId, fromStart = fromStart,
                        audioTitle = rememberedAudioTitle("episode", episodeId, show.id),
                        warm = warm,
                    )
                    spent.filter { it != start?.session?.sessionId }.forEach { sid -> gps.teardownScope.launch { api.closeSession(sid) } }
                    if (start != null) {
                        gps.loadEpisode(
                            player = player, api = api, show = show,
                            episodeId = episodeId, season = season, episode = episode,
                            streamUrl = start.session.url, sessionId = start.session.sessionId,
                            seekToSec = start.seekToSec,
                            session = start.session,
                        )
                        gps.playUnmuted(player)
                    } else if (api.canStream) {
                        autoPlayDebridEpisode(sIdx, eIdx, fromStart)
                    } else {
                        throw IllegalStateException("No stream available for episode $episodeId (no local file, debrid disabled)")
                    }
                }
            } catch (e: Exception) {
                gps.failWith(e, listOf(
                    "Show: ${show.title}",
                    "Episode: S${season.number}E${episode.number} ${episode.title}",
                    "ID: $episodeId",
                ))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        page(
            ShowPlayback(
                show = show.withReportedProgress(gps.reportedPositions),
                outlook = when {
                    streamed == null || onDisk || open -> StreamOutlook.Ready
                    else -> finder.outlook(streamed) ?: StreamOutlook.Finding
                },
                keep = rememberKeepAction(api, gps, "episode", streamedEpisodeIds),
                play = play,
                stream = if (api.canStream && supportsVideoPlayback) { sIdx, eIdx -> autoPlayDebridEpisode(sIdx, eIdx) } else null,
                pickStream = pickEpisodeStream.takeIf { api.canStream && supportsVideoPlayback },
            ),
        )
    }
}

/** Only for a show nobody has begun; once under way, where to go next is the server's call. */
private fun TvShow.unstartedFirstEpisode(): String? {
    val episodes = seasons.filter { it.number > 0 }.sortedBy { it.number }.flatMap { it.episodes }
    if (episodes.any { it.isWatched || (it.watchProgress ?: 0f) > 0f }) return null
    return episodes.firstOrNull()?.id
}

private fun findEpisode(show: TvShow, episodeId: String): Pair<Season?, Episode?> {
    val seasonObj = show.seasons.find { s -> s.episodes.any { it.id == episodeId } }
    val episode = seasonObj?.episodes?.find { it.id == episodeId }
    return seasonObj to episode
}

internal suspend fun GlobalPlayerState.loadEpisode(
    player: Player,
    api: KobblerApi,
    show: TvShow,
    episodeId: String,
    season: Season?,
    episode: Episode?,
    streamUrl: String,
    sessionId: String?,
    seekToSec: Int = 0,
    session: KobblerApi.StreamSession? = null,
    isDebrid: Boolean = false,
) {
    val subtitle = season?.let { s -> episode?.let { e -> "S${s.number} E${e.number} • ${e.title}" } }
    load(
        player = player, api = api,
        type = "episode", id = episodeId,
        streamUrl = streamUrl, newSessionId = sessionId,
        newTitle = show.title,
        newSubtitle = subtitle,
        newPosterUrl = show.posterUrl, newBackdropUrl = show.backdropUrl, newLogoUrl = show.logoUrl,
        destination = Destination.TvShowDetail(show.id),
        seekToSec = seekToSec,
        session = session,
    )
    // Travels with the load: a local load after a debrid one must clear the flag,
    // or auto-advance and session recovery misread the source of the playback.
    this.isDebrid = isDebrid
}

/**
 * The episode [delta] steps from [currentEpId] in broadcast order, across season
 * boundaries. Null at either end of the show.
 */
internal fun neighbourEpisode(show: TvShow, currentEpId: String?, delta: Int): Triple<Int, Int, Episode>? {
    if (currentEpId == null) return null
    val allEps = show.runFrom(show.seasons.indexOfEpisode(currentEpId)?.first ?: return null)
    val currentIdx = allEps.indexOfFirst { it.third.id == currentEpId }
    if (currentIdx < 0) return null
    return allEps.getOrNull(currentIdx + delta)?.takeIf { it.third.id != null }
}

/** The next episode, unless it is not out yet: its search would find nothing, or a fake. */
internal fun followingEpisode(show: TvShow, currentEpId: String?, today: LocalDate = localToday()): Triple<Int, Int, Episode>? {
    val next = neighbourEpisode(show, currentEpId, 1) ?: return null
    val airs = next.third.airDate
    val playingAirs = neighbourEpisode(show, currentEpId, 0)?.third?.airDate
    val out = when {
        next.third.filePath != null || next.third.copyOnDisk -> true
        // Undated after a dated one is announced, not released.
        airs == null -> playingAirs == null
        else -> airs <= today || (playingAirs != null && playingAirs > today.plus(EarlyReleaseDays, DateTimeUnit.DAY))
    }
    return next.takeIf { out }
}

/** Kobbler's EARLY_RELEASE_DAYS: a stream further ahead than this shows the listing's dates run late. */
private const val EarlyReleaseDays = 3

private fun episodeById(show: TvShow, episodeId: String): Triple<Int, Int, Episode>? {
    show.seasons.forEachIndexed { sIdx, season ->
        season.episodes.forEachIndexed { eIdx, ep ->
            if (ep.id == episodeId) return Triple(sIdx, eIdx, ep)
        }
    }
    return null
}

private fun playNeighbourEpisode(
    scope: CoroutineScope,
    api: KobblerApi,
    player: Player?,
    gps: GlobalPlayerState,
    show: TvShow,
    target: Triple<Int, Int, Episode>,
    onStartCaching: (walk: DebridPlayback, caching: WalkResult.Caching, sIdx: Int, eIdx: Int, episodeId: String) -> Unit,
    choose: (episodeId: String) -> Unit,
    allowDebridFallback: Boolean = true,
    autoAdvance: Boolean = false,
) {
    val (sIdx, eIdx, ep) = target
    val epId = ep.id ?: return
    val season = show.seasons[sIdx]
    val streams = ep.filePath == null && api.canStream && allowDebridFallback
    val open: suspend () -> Unit = {
        try {
            // What a stream is opened over comes back if the start is called off, so it keeps its session.
            val oldSid = gps.sessionId.takeUnless { streams }
            if (oldSid != null) gps.teardownScope.launch { api.closeSession(oldSid) }
            val start = startPlayback(api, "episode", epId, audioTitle = rememberedAudioTitle("episode", epId, show.id))
            if (start == null && ep.filePath != null) {
                throw IllegalStateException("Episode $epId has a library file but no playback session")
            }
            if (start != null && player != null) {
                gps.loadEpisode(
                    player = player, api = api, show = show,
                    episodeId = epId, season = season, episode = ep,
                    streamUrl = start.session.url, sessionId = start.session.sessionId,
                    seekToSec = start.seekToSec,
                    session = start.session,
                )
                gps.playUnmuted(player)
            } else if (allowDebridFallback && api.canStream && player != null) {
                val claimed = gps.instant.claim(api, StreamTarget.episode(epId))
                val onDisk = if (claimed == null) api.localStreamOption("episode", epId) else null
                val searchResult = if (claimed == null && onDisk == null) runCatching { api.streamSearch(episodeId = epId) }.getOrNull() else null
                if (claimed != null || onDisk != null || !searchResult?.options.isNullOrEmpty()) {
                    tryPlayTvWithFallback(
                        api = api, player = player, gps = gps, show = show,
                        episodeId = epId, seasonIdx = sIdx, episodeIdx = eIdx,
                        search = { searchResult ?: api.streamSearch(episodeId = epId) },
                        picked = null,
                        resumeSec = (api.getEpisodeProgress(epId) ?: 0),
                        onCaching = { walk, c -> onStartCaching(walk, c, sIdx, eIdx, epId) },
                        claim = { claimed },
                        local = { onDisk },
                    )
                } else {
                    // Nothing on debrid for this episode (not aired yet, no release
                    // found). Clean stop rather than a dead player surface.
                    gps.stop(player, api, scope)
                }
            } else if (player != null) {
                // Not in the library, and this playback is not a debrid stream, so
                // no debrid hunt: stopping is the same outcome as the end of a show.
                // Starting it manually still searches.
                gps.stop(player, api, scope)
            }
        } catch (e: OfflineException) {
            // Running past a download with no server is the end of what can be watched,
            // as the end of a show is; a skip the viewer asked for still says why.
            if (autoAdvance && player != null) gps.stop(player, api, scope)
            else gps.failWith(e, listOf("Switching episode failed", "Show: ${show.title}", "Episode: S${season.number}E${ep.number} ${ep.title}"))
        } catch (e: Exception) {
            gps.failWith(e, listOf(
                "Switching episode failed",
                "Show: ${show.title}",
                "Episode: S${season.number}E${ep.number} ${ep.title}",
                "ID: $epId",
            ))
        }
    }
    if (!streams || player == null) {
        scope.launch { open() }
        return
    }
    gps.startStream(
        scope, player, streamedEpisode(show, season, ep, epId),
        choose = { choose(epId) },
        // Nothing to go back to once an episode has run out.
        onCalledOff = { if (autoAdvance) gps.stop(player, api, scope) },
        play = open,
    )
}

private fun streamedEpisode(show: TvShow, season: Season, episode: Episode, id: String) = StreamedTitle(
    id, show.title, "S${season.number} E${episode.number} • ${episode.title}",
    show.posterUrl, show.backdropUrl, show.logoUrl,
)

private fun onEpisodeFinishedHandler(
    scope: CoroutineScope,
    api: KobblerApi,
    player: Player?,
    gps: GlobalPlayerState,
    show: TvShow,
    onStartCaching: (walk: DebridPlayback, caching: WalkResult.Caching, sIdx: Int, eIdx: Int, episodeId: String) -> Unit,
    choose: (episodeId: String) -> Unit,
): () -> Unit = {
    val next = followingEpisode(show, gps.mediaId)
    if (next != null) {
        // Auto-advance follows the current source: stored playback only advances
        // to the next stored file; debrid playback keeps streaming. Explicit skips
        // and manual starts always keep the debrid fallback.
        playNeighbourEpisode(scope, api, player, gps, show, next, onStartCaching, choose, allowDebridFallback = gps.isDebrid, autoAdvance = true)
    } else if (player != null && gps.mediaId != null) {
        gps.stop(player, api, scope)
    }
}

internal suspend fun tryPlayTvWithFallback(
    api: KobblerApi,
    player: Player?,
    gps: GlobalPlayerState,
    show: TvShow,
    episodeId: String,
    seasonIdx: Int,
    episodeIdx: Int,
    search: suspend () -> StreamSearchResult,
    picked: StreamOption?,
    resumeSec: Int = 0,
    onCaching: (DebridPlayback, WalkResult.Caching) -> Unit,
    claim: (suspend () -> InstantStart?)? = null,
    local: suspend () -> StreamOption? = { api.localStreamOption("episode", episodeId) },
) {
    if (player == null) return
    val season = show.seasons.getOrNull(seasonIdx)
    val episode = season?.episodes?.getOrNull(episodeIdx)
    lateinit var walk: DebridPlayback
    walk = DebridPlayback(
        api = api, gps = gps, search = search,
        resolve = { opt, resume ->
            api.streamResolve(
                option = opt, mediaType = "episode", mediaId = episodeId, startTime = resumeRequestSeconds(resume),
                audioTitle = rememberedAudioTitle("episode", episodeId, show.id),
                heard = gps.heardAudio(episodeId),
            )
        },
        play = { _, session, resume ->
            gps.loadEpisode(
                player = player, api = api, show = show,
                episodeId = episodeId, season = season, episode = episode,
                streamUrl = session.url, sessionId = session.sessionId,
                seekToSec = resumeSeekSeconds(resume, session.serverStartSeconds),
                session = session,
                isDebrid = true,
            )
            gps.playUnmuted(player)
            gps.isFullscreen = true
        },
        onCaching = { onCaching(walk, it) },
        want = episode?.takeIf { it.canBeWanted(api.canWant) }?.let { WantAction { api.wantEpisode(episodeId) } },
        title = show.title,
        posterUrl = show.posterUrl,
        logoUrl = show.logoUrl,
        context = listOf(
            "Show: ${show.title}",
            "Episode: S${season?.number ?: "?"}E${episode?.number ?: "?"} ${episode?.title ?: ""}",
            "ID: $episodeId",
        ),
        claim = claim,
        local = local,
    )
    walk.start(picked, resumeSec)
}

