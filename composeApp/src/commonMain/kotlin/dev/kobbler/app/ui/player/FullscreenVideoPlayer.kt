package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.then
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.app.data.SessionChapter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackLifecycle
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.accentFor
import dev.kobbler.app.ui.components.rememberArtTone
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.dashboard.livetv.surface
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.app.ui.safeContentPadding
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.DiscKey
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.PlayerState
import dev.kobbler.kobplayer.VideoSurface
import dev.kobbler.kobplayer.mapState
import dev.kobbler.kobplayer.pointDiscAt
import dev.kobbler.kobplayer.ui.DiscControls
import dev.kobbler.kobplayer.ui.MenuToggle
import dev.kobbler.kobplayer.ui.OverlayChapter
import dev.kobbler.kobplayer.ui.PlayerControlsState
import dev.kobbler.kobplayer.ui.RoundButton
import dev.kobbler.kobplayer.ui.SubtitleTiming
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val OneBackPressMs = 1_000L

@Composable
fun FullscreenVideoPlayer(
    player: Player,
    state: GlobalPlayerState,
    api: KobblerApi,
    formFactor: FormFactor,
    onBack: () -> Unit,
    onFinished: (() -> Unit)? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    videoSurface: (@Composable (Modifier) -> Unit)? = null,
    section: Section = Section.Movies,
    onOpenGuide: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val mediaId = state.mediaId
    val mediaType = state.mediaType
    // Raised by beginPreparing before there is a session: the stream is still being found.
    if (mediaId == null || mediaType == null) {
        if (state.isPreparing) PendingStart(state, KobappTheme.colors.accentFor(section))
        return
    }
    val colors = KobappTheme.colors
    val accent = colors.accentFor(section)
    val tuner = mediaType == "livetv"
    val isLive = tuner || mediaType == "iptv"

    // One rule for every press that moves the playhead, so no control can find the end of
    // a live playlist on its own. See liveSafeSeekMs.
    val seekPlayerTo: (Long) -> Unit = { playerMs ->
        player.seekTo(if (tuner) liveSafeSeekMs(playerMs, player.durationMs.value) else playerMs)
    }
    PlayerSessionEffects(player, state, api, formFactor, mediaId, mediaType, seekPlayerTo)

    val controls = remember { PlayerControlsState() }
    var pane by remember { mutableStateOf<PlayerPane?>(null) }
    var playOnOpen by remember { mutableStateOf(false) }
    var editing by remember(mediaId) { mutableStateOf(false) }

    val isPlaying by player.isPlaying.collectAsState()
    val playerState by player.state.collectAsState()
    val pictureUp by player.pictureShown.collectAsState()
    val buffered by player.bufferPercent.collectAsState()
    val speed by player.playbackSpeed.collectAsState()
    val isInPip by PlaybackLifecycle.isInPipModeFlow.collectAsState()

    // Everything below this line is in absolute media time; the player's own clock only
    // reappears at seekTo. See [PlayerTimeline].
    val timeline = state.timeline
    val position = remember(player, timeline) { player.currentMs.mapState(timeline::toAbsoluteMs) }
    val playerDurationMs by player.durationMs.collectAsState()
    val durationMs = timeline.absoluteDurationMs(playerDurationMs)
    val seekTo: (Long) -> Unit = { absoluteMs -> seekPlayerTo(timeline.toPlayerMs(absoluteMs)) }

    val finishTitle: suspend () -> Unit = {
        state.reportProgress(api, mediaType, mediaId, timeline.absoluteDurationMs(player.durationMs.value), finished = true)
        // Only a show has somewhere to go next. A film had nowhere, and so went nowhere:
        // the player stayed up over a stream that had stopped, on a frozen last frame.
        when {
            mediaType == CatchupType -> backToLive(player, state, api)
            onFinished != null -> onFinished()
            else -> onBack()
        }
    }
    // Credits usually run to EOF, and a seek onto the very end of a stream is one VLC
    // drops — the playhead blinks and stays put. Ending the title is what was asked for.
    // Paused first so a film's exit stops rather than carrying the credits into the mini player.
    val skipTo: (Long?) -> Unit = { toMs ->
        if (toMs != null) seekTo(toMs)
        else {
            player.pause()
            scope.launch { finishTitle() }
        }
    }

    val next = remember(state.episodeShow, mediaId, state.isDebrid) {
        state.episodeShow?.takeIf { mediaType == "episode" }?.let { neighbourEpisode(it, mediaId, 1) }?.takeIf { it.third.filePath != null || state.isDebrid }
    }
    val creditsMarked = state.skipSegments.any { it.segmentType == "credits" }
    var waitingForNext by remember(mediaId) { mutableStateOf(false) }
    LaunchedEffect(playerState) {
        if (playerState != PlayerState.FINISHED) {
            waitingForNext = false
            return@LaunchedEffect
        }
        if (editing) return@LaunchedEffect
        // Without marked credits the viewer has not been asked yet.
        if (next != null && !creditsMarked) waitingForNext = true else finishTitle()
    }

    val cues = rememberThumbnailCues(state, api)
    val tracks = rememberPlayerTracks(state, player, api)
    val shaping = rememberPictureShaping(state, player)

    val discMenu by player.discMenu.collectAsState()
    val disc = if (discMenu == DiscMenu.None) null else DiscControls(
        menu = discMenu, hasLength = durationMs > 0, onKey = player::sendDiscKey,
        onPoint = { at, picture, press -> player.pointDiscAt(at.x, at.y, picture.width, picture.height, crop = null, press) },
    )

    val live = if (isLive) rememberLiveView(state, player, api, position, durationMs, seekTo) else null
    if (isLive) {
        LiveScheduleFeed(state, api)
        if (tuner) {
            LiveBufferPoll(state, api, player)
            LiveNowPoll(state, api)
        } else {
            IptvRecordingPoll(state, api)
        }
    }

    val skipSegments = state.skipSegments
    val part by player.currentMs.collectAsPlayheadState(skipSegments, timeline) { ms ->
        val seconds = timeline.toAbsoluteMs(ms) / 1000
        skipSegments.firstOrNull { seconds >= it.startSeconds && seconds < it.endSeconds }
    }
    val offer = if (waitingForNext) Offer.Next("end", atEnd = true)
    else remember(part, skipSegments, durationMs, mediaType, next, state.adPosture) {
        offerFor(part, skipSegments, durationMs, film = mediaType == "movie", hasNext = next != null, adPosture = state.adPosture)
    }
    val prompt = rememberPromptState(offer, controls, isPlaying) { scope.launch { finishTitle() } }
    AutoSkipAds(state, part.takeUnless { editing }, prompt) { skipTo(it.endMs.takeIf { end -> durationMs <= 0 || end < durationMs - 5_000 }) }

    // A dropout later on starts again too, and that is not a change of channel.
    LaunchedEffect(state.isStarting) { if (!state.isStarting) state.live.arriving = false }

    val changeTo: (PlayerChannel) -> Unit = { channel ->
        pane = null
        controls.hide()
        state.loadingError = null
        scope.launch { switchChannel(channel, player, state, api) }
    }
    val dial = rememberChannelDial(changeTo)
    if (isLive) dial.column = rememberChannelColumn(api, iptv = !tuner)
    LaunchedEffect(controls.visible) { if (controls.visible) dial.close() }
    val stepRow: (Int) -> Unit = { by -> controls.hide(); dial.step(mediaId, by) }
    val previous = state.live.previous?.takeIf { isLive && it.id != mediaId }
    val record = rememberRecordControl(state, api)

    val canPickEpisode = state.episodeShow != null && state.onPlayEpisode != null && mediaType == "episode"
    LaunchedEffect(isLive, canPickEpisode) {
        if (pane == PlayerPane.Channels && !isLive || pane == PlayerPane.Episodes && !canPickEpisode) pane = null
    }
    val openChannels = { pane = PlayerPane.Channels }

    val saveAndBack = {
        state.reportOnExit(api, mediaType, mediaId, timeline.toAbsoluteMs(player.currentMs.value))
        onBack()
    }
    val popupOverFilm = discMenu == DiscMenu.Showing && state.discPlaysFilm
    var closingPopup by remember { mutableStateOf(false) }
    val closePopup: () -> Unit = {
        if (!closingPopup) {
            closingPopup = true
            player.sendDiscKey(DiscKey.PopupMenu)
            // Android 16 sends one press twice, as a key and as a back gesture. The second must
            // neither open the pop-up again nor, once it has closed, leave the player.
            scope.launch {
                delay(OneBackPressMs)
                closingPopup = false
            }
        }
    }
    val backKey = {
        when {
            popupOverFilm || closingPopup -> closePopup()
            prompt.showing != null && !controls.visible -> prompt.dismiss()
            else -> saveAndBack()
        }
    }

    // Every layer the app draws over the player. Each owns the D-pad while it is up, so
    // the chrome underneath leaves focus traversal ([focusInert]) and stays put rather
    // than timing out — the control a layer was opened from has to still be there when it
    // closes. A tune's own preparing shell counts: it covers the player too.
    val busy = state.live.busy
    val overlaid = pane != null || state.isPreparing || playOnOpen || state.loadingError != null || busy != null || editing
    // A panel registers into this same scope rather than hosting its own, so entry focus
    // for it is this scope's preferred pass — which lands on the current channel's or
    // episode's card.
    val focusScope = LocalFocusScope.current
    LaunchedEffect(pane) { if (pane != null && pane != PlayerPane.FindSubtitles) focusScope.focusFirst() }

    InterceptBack(enabled = !overlaid && (dial.open || controls.menu != null || popupOverFilm || closingPopup || (prompt.showing != null && !controls.visible))) {
        when {
            dial.open -> dial.close()
            controls.menu != null -> controls.closeMenu()
            popupOverFilm || closingPopup -> closePopup()
            else -> prompt.dismiss()
        }
    }
    InterceptBack(enabled = pane != null) { pane = null }

    val volume = if (formFactor == FormFactor.Desktop) rememberVolumeControl(player) else null
    val shortcuts = PlayerShortcuts(
        live = isLive,
        onStepRow = stepRow,
        onStepNumber = { by -> controls.hide(); dial.step(mediaId, by, numbers = true) },
        onLastChannel = previous?.let { { changeTo(it) } },
        onDigit = if (tuner) ({ controls.hide(); dial.type(it) }) else null,
        onChannels = openChannels.takeIf { isLive },
        onEpisodes = { pane = PlayerPane.Episodes }.takeIf { canPickEpisode },
        onRecord = record?.takeIf { it.enabled }?.toggle,
        onNext = if (isLive) ({ dial.step(mediaId, 1, numbers = true) }) else state.onSkipNext,
        onPrevious = if (isLive) ({ dial.step(mediaId, -1, numbers = true) }) else state.onSkipPrevious,
        onTakePrompt = {
            when (val shown = prompt.showing) {
                null -> false
                is Offer.Skip -> { skipTo(shown.toMs); true }
                is Offer.Next -> { scope.launch { finishTitle() }; true }
            }
        },
        onMute = { volume?.onMute() },
        onFullscreen = onToggleFullscreen,
        onPlayPause = { state.togglePlayback(player, api, scope); controls.show() },
        onDiscMenu = disc?.let { { key -> controls.hide(); player.sendDiscKey(key) } },
        onStepBy = { by -> seekTo((position.value + by).coerceAtLeast(0)); controls.show() },
    )

    val art = state.posterUrl.takeUnless { isLive }
    val tone = rememberArtTone(art, accent)
    val scrim = if (live != null) live.cell?.tint.surface(0.06f) else remember(tone, colors) { lerp(colors.bg, tone, 0.3f) }

    Box(
        Modifier.fillMaxSize()
            .then(if (videoSurface == null) Modifier.background(colors.bg) else Modifier)
            .onPreviewKeyEvent { event ->
                when {
                    overlaid || isInPip -> false
                    isLive && dial.handle(event, controls, mediaId, openChannels) -> true
                    prompt.skipped != null && !controls.visible && event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft -> { prompt.goBack(seekTo); true }
                    else -> shortcuts.handle(event, controls)
                }
            },
    ) {
        // Player chrome stays composed under the overlays drawn on top of it — contain it.
        Box(Modifier.focusKeyGroup("player").focusInert(overlaid)) {
            if (videoSurface != null) videoSurface(Modifier.fillMaxSize()) else VideoSurface(player, Modifier.fillMaxSize())
            if (!isInPip) {
                val chrome = formFactor.playerChrome()
                PlayerOverlay(
                    title = live?.title ?: state.title,
                    logoUrl = state.logoUrl,
                    subtitle = if (live != null) live.subtitle else state.subtitle,
                    aside = if (live != null) live.aside else endsAt(position, if (disc?.hasInput == true) 0 else durationMs, speed),
                    heading = live?.heading,
                    notice = live?.notice,
                    isPlaying = isPlaying,
                    paused = playerState == PlayerState.PAUSED,
                    position = live?.position ?: position,
                    // Behind a menu runs its loop, not something to seek in.
                    durationMs = live?.durationMs ?: if (disc?.hasInput == true) 0 else durationMs,
                    range = live?.range,
                    live = live?.standing,
                    onPlayPause = { state.togglePlayback(player, api, scope) },
                    onSeek = live?.seek ?: seekTo,
                    onBack = saveAndBack,
                    onBackKey = backKey,
                    // Only a desktop window has a windowed mode worth toggling into. On a TV the
                    // control is a dead end that costs a D-pad stop; on a phone, leaving
                    // fullscreen also released the landscape lock and let the player turn portrait.
                    onToggleFullscreen = onToggleFullscreen.takeIf { formFactor == FormFactor.Desktop },
                    isFullscreen = isFullscreen,
                    volume = volume,
                    audioTracks = tracks.audio, selectedAudioTrack = tracks.selectedAudio, onSelectAudioTrack = tracks.selectAudio,
                    subtitleTracks = tracks.subtitles, selectedSubtitleTrack = tracks.selectedSubtitle, onSelectSubtitleTrack = tracks.selectSubtitle,
                    onFindSubtitles = if (state.sessionId != null && mediaType in FindsSubtitles) ({ pane = PlayerPane.FindSubtitles }) else null,
                    subtitleTiming = SubtitleTiming(state.subtitleDelayMs) { state.subtitleDelayMs = it },
                    evenVolume = MenuToggle(normalizeVolume) { normalizeVolume = it },
                    playbackSpeed = speed.takeUnless { isLive },
                    onSetPlaybackSpeed = { player.setPlaybackSpeed(it) },
                    shape = shaping.shape, onSetShape = shaping.onShape,
                    trimBars = MenuToggle(trimBlackBars) { trimBlackBars = it; player.setPictureCrop(state.pictureCrop()) },
                    chapterMarkers = remember(durationMs, state.chapters) { chapterMarks(state.chapters, durationMs) },
                    regions = remember(durationMs, skipSegments, accent) { segmentRegions(skipSegments, durationMs, accent) },
                    chapters = remember(state.chapters) { state.chapters.map { OverlayChapter(it.title?.takeIf(String::isNotBlank) ?: "Chapter ${it.index + 1}", (it.startSeconds * 1000).toLong()) } },
                    actions = playerActions(
                        state = state, onDiscMenu = shortcuts.onDiscMenu, live = live, record = record, previous = previous, canPickEpisode = canPickEpisode,
                        onLast = { previous?.let(changeTo) }, onChannels = openChannels,
                        onEpisodes = { pane = PlayerPane.Episodes }, onLive = { backToLive(player, state, api) }, onStreams = { pane = PlayerPane.Streams },
                    ),
                    more = if (isLive) emptyList() else moreItems(state, api, onEditSkips = { controls.closeMenu(); editing = true }),
                    playingLine = playingLine(state),
                    onStepChannel = stepRow.takeIf { isLive },
                    colors = playerColors(accent, scrim),
                    controls = controls,
                    loading = state.isStarting && !state.isPreparing,
                    // The preparing shell carries its own logo, and a channel change its own title.
                    pictureShown = pictureUp && !state.isStarting || state.isPreparing || state.channelComing != null,
                    startStatus = state.startStatus(buffered),
                    thumbnailPreview = if (cues.isEmpty()) null else { fraction -> ThumbnailPreview(cues = cues, durationMs = live?.durationMs ?: durationMs, seekFraction = fraction) },
                    chapterThumbnail = if (cues.isEmpty()) null else { startMs -> ThumbnailFrame(cues = cues, atMs = startMs, width = 200.dp) },
                    sideGestures = if (formFactor == FormFactor.Phone) rememberPhoneGestures(player, onSwipeChannel = if (isLive) ({ stepRow(if (it) 1 else -1) }) else null) else null,
                    // Nothing airs ahead of the live edge, so the press that would have
                    // seeked there opens the channel list instead — the one thing a remote
                    // reaches for mid-programme.
                    onSeekPastEnd = openChannels.takeIf { live?.endsLive == true },
                    overlaid = overlaid,
                    veiled = pane != null || editing,
                    prompt = cornerPrompt(state, prompt, next, chrome, cues, seekTo, onSkip = skipTo, onNext = { scope.launch { finishTitle() } }, onPlay = { player.play() }),
                    disc = disc,
                    topEndControls = {
                        if (formFactor != FormFactor.TV) MiniPlayerButton { state.isMiniPlayer = true; state.isFullscreen = false }
                        // A TV is a cast target, not a sender, and live has no receiver-side
                        // story — the channel is this device's tuner.
                        if (formFactor != FormFactor.TV && !isLive && disc == null && mediaType != CatchupType) PlayOnButton(Modifier.focusKey("ctrl.cast"), colors.textHi, onOpenChange = { playOnOpen = it })
                    },
                )
                if (!overlaid) LiveNotes(state, live?.title.orEmpty(), formFactor, controls.visible)
                PlayerNote(state, Modifier.align(Alignment.TopCenter).safeContentPadding().padding(top = KobappTheme.dimens.s6))
                if (dial.open && !overlaid) ChannelDialCard(dial, mediaId, formFactor)
            }
        }

        Box(Modifier.focusInert(pane != null)) {
            PlaybackFailurePanel(
                state, player, api,
                waysOut = if (!isLive) emptyList() else listOfNotNull(
                    WayOut("nextstream", "Try another stream") { scope.launch { tryNextStream(state, player, api) } }.takeIf { !tuner && state.live.streamCount > 1 },
                    previous?.let { WayOut("last", "Back to ${it.name}") { changeTo(it) } },
                    WayOut("channels", "Channels", openChannels),
                ),
            )
        }
        PlayerPanes(
            pane, state, api, formFactor, accent,
            onPickChannel = changeTo,
            onPickStream = { stream ->
                pane = null
                state.live.channel?.iptv?.let { channel -> scope.launch { switchIptvChannel(channel, player, state, api, stream.id) } }
            },
            onSubtitle = { state.addSubtitle(it, player) },
            onOpenGuide = onOpenGuide,
            onDismiss = { pane = null },
        )
        if (editing) SkipEditor(player, state, api, formFactor, durationMs, cues) { editing = false }
        if (busy != null) BusyTuners(busy, dial.column, formFactor, onPick = changeTo) { state.live.busy = null }
        if (state.isPreparing) {
            PreparingShell(state = state, accent = accent, inert = pane != null, onCancel = { state.cancelStart(player, api, scope) })
        }
    }
}

private val FindsSubtitles = setOf("movie", "episode")

private fun GlobalPlayerState.addSubtitle(track: PlaybackSubtitleTrackDto, player: Player) {
    serverSubtitleTracks = serverSubtitleTracks.filterNot { it.trackId == track.trackId } + track
    if (track.trackId != null && !track.url.isNullOrBlank()) {
        player.selectSubtitleTrack(null)
        selectedServerSubtitleTrackId = track.trackId
    }
}

private fun chapterMarks(chapters: List<SessionChapter>, durationMs: Long): List<Float> =
    if (durationMs <= 0) emptyList() else chapters.map { (it.startSeconds * 1000 / durationMs).toFloat() }.filter { it in 0.01f..0.99f }

@Composable
private fun endsAt(position: StateFlow<Long>, durationMs: Long, speed: Float): String? {
    if (durationMs <= 0) return null
    val clock = rememberGuideClock(active = true)
    val end by position.collectAsPlayheadState(durationMs, speed, clock.now) { ms ->
        (clock.now + ((durationMs - ms).coerceAtLeast(0) / speed).toLong().milliseconds).localHhMm()
    }
    return "Ends at $end"
}

@Composable
private fun MiniPlayerButton(onClick: () -> Unit) {
    RoundButton("Small window", Icons.Outlined.PictureInPictureAlt, onClick, playerColors(), 48.dp, 24.dp, Modifier.focusKey("ctrl.mini", entryEligible = false), named = true)
}
