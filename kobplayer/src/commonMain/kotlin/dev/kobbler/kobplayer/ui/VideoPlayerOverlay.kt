package dev.kobbler.kobplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.kobbler.kobplayer.TrackInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** Where a live channel stands. [behind] is null at the live edge. */
class LiveStanding(
    val behind: String?,
    val onGoLive: () -> Unit,
    /** Live has gone to a recording: what is saved still plays, but there is no edge to go to. */
    val edgeTaken: Boolean = false,
)

// The live edge is a polled figure and the playhead chases it, so "at the end" is a
// second's grace rather than an equality.
private const val PastEndSlackMs = 1_000L

// Long enough for AnimatedVisibility to compose and lay out the transport, short enough
// not to fight a viewer who has already moved off it.
private const val EntryFocusFrames = 8

private const val TapSkipMs = 10_000L

/**
 * The player's controls over the picture: what is playing, a bar, and one row of buttons whose
 * menus open where they were pressed.
 */
@Composable
fun VideoPlayerOverlay(
    title: String,
    subtitle: String? = null,
    /** What comes after: the next programme, or when this one ends. */
    aside: String? = null,
    heading: PlayerHeading? = null,
    notice: String? = null,
    logoUrl: String? = null,
    isPlaying: Boolean,
    /** Paused by the viewer, wherever from; unlike !isPlaying, not while buffering. */
    paused: Boolean = false,
    /**
     * Collected only while the controls are shown. A state read in composition even once
     * wakes the recomposer on every later write, so one held above the chrome cost a vsync
     * per tick for the rest of the title with nothing on screen reading it.
     */
    position: StateFlow<Long>,
    durationMs: Long,
    range: BarRange? = null,
    live: LiveStanding? = null,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onBack: () -> Unit,
    /** A remote's or keyboard's Back, which may have something smaller to close first. */
    onBackKey: () -> Unit = onBack,
    onToggleFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    volume: VolumeControl? = null,
    audioTracks: List<TrackInfo> = emptyList(),
    selectedAudioTrack: TrackInfo? = null,
    onSelectAudioTrack: (TrackInfo?) -> Unit = {},
    subtitleTracks: List<TrackInfo> = emptyList(),
    selectedSubtitleTrack: TrackInfo? = null,
    onSelectSubtitleTrack: (TrackInfo?) -> Unit = {},
    onFindSubtitles: (() -> Unit)? = null,
    subtitleTiming: SubtitleTiming? = null,
    evenVolume: MenuToggle? = null,
    /** Null on live, which plays at its own speed. */
    playbackSpeed: Float? = 1f,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    shapes: List<PictureShape> = PictureShape.entries,
    shape: PictureShape = PictureShape.Fit,
    onSetShape: (PictureShape) -> Unit = {},
    trimBars: MenuToggle? = null,
    chapterMarkers: List<Float> = emptyList(),
    regions: List<SeekBarRegion> = emptyList(),
    chapters: List<OverlayChapter> = emptyList(),
    actions: List<PlayerAction> = emptyList(),
    more: List<MoreItem> = emptyList(),
    playingLine: String? = null,
    onStepChannel: ((step: Int) -> Unit)? = null,
    colors: PlayerColors = PlayerColors(),
    controls: PlayerControlsState = remember { PlayerControlsState() },
    modifier: Modifier = Modifier,
    /**
     * The stream is still opening. Suppresses every control: they are drawn from a
     * position and a duration that do not exist yet.
     */
    loading: Boolean = false,
    /**
     * A picture of this title has been on screen. Until then its logo breathes over the
     * surface; a player that only says it is playing may be seconds from its first frame.
     */
    pictureShown: Boolean,
    thumbnailPreview: (@Composable (seekFraction: Float) -> Unit)? = null,
    chapterThumbnail: (@Composable (startMs: Long) -> Unit)? = null,
    sideGestures: SideGestureConfig? = null,
    chrome: PlayerChrome = PlayerChrome.Pointer,
    /**
     * The host has a layer of its own over the player — a channel list, a search panel —
     * which owns the D-pad for as long as it is up. The transport stays put underneath it
     * rather than timing out: it is what the viewer comes back to.
     */
    overlaid: Boolean = false,
    /** That layer is a list beside the picture, and the controls would show through under it. */
    veiled: Boolean = false,
    /**
     * RIGHT pressed with nothing ahead of the playhead. A live tune has the channel list
     * there; everything else leaves it null and the press stays a seek.
     */
    onSeekPastEnd: (() -> Unit)? = null,
    focusDecoration: ControlFocus = { Modifier },
    /**
     * The one thing the host is offering right now: skip the intro, play the next episode. In the
     * corner over a clear picture, and [compact] beside the title while the controls are up. The
     * modifier goes on its main button, which is how the overlay hands it the D-pad.
     */
    prompt: (@Composable (focus: Modifier, compact: Boolean) -> Unit)? = null,
    /** Set while a disc plays with its own menus. */
    disc: DiscControls? = null,
    topEndControls: @Composable RowScope.() -> Unit = {},
) {
    val tv = chrome == PlayerChrome.Tv
    val touch = chrome == PlayerChrome.Touch
    val controlsVisible = controls.visible
    val menu = controls.menu
    var seekingTo by remember { mutableStateOf<Float?>(null) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var litChapter by remember(menu) { mutableStateOf<Int?>(null) }

    val surfaceFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    val promptFocus = remember { FocusRequester() }
    val buttonFocus = remember { mutableMapOf<String, FocusRequester>() }
    var lastButton by remember { mutableStateOf<String?>(null) }
    var surfaceFocused by remember { mutableStateOf(false) }
    var seekBarFocused by remember { mutableStateOf(false) }
    var promptFocused by remember { mutableStateOf(false) }
    val keysAhead = remember { KeysAhead() }
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val buttonAt = remember { mutableStateMapOf<String, Rect>() }

    // rememberUpdatedState so pointerInput (keyed on Unit) always reads fresh values
    val positionNow by rememberUpdatedState(position)
    val durationNow by rememberUpdatedState(durationMs)
    val onSeekNow by rememberUpdatedState(onSeek)
    val onPlayPauseNow by rememberUpdatedState(onPlayPause)
    val loadingNow by rememberUpdatedState(loading)
    val pausedNow by rememberUpdatedState(paused)
    val sideGesturesNow by rememberUpdatedState(sideGestures)

    val discHolds = disc?.hasInput == true && !controlsVisible && !loading && !overlaid
    val discNow by rememberUpdatedState(disc.takeIf { discHolds })
    LaunchedEffect(disc?.hasInput) { if (disc?.hasInput == true && !paused) controls.hide() }

    // A stream that never finishes opening keeps every control away, and so does a disc's menu,
    // and with them the only way out on a touch screen: a tap brings back the bar with the back arrow.
    var exitVisible by remember { mutableStateOf(false) }
    LaunchedEffect(exitVisible, controls.interactions) {
        if (exitVisible) {
            delay(4000)
            exitVisible = false
        }
    }
    if (!loading && !discHolds) exitVisible = false
    fun showExit() {
        exitVisible = true
        controls.interactions++
    }

    var remoteShown by remember { mutableStateOf(true) }
    val remoteOffset = remember { mutableStateOf(Offset.Zero) }

    val pointer = remember { PointerActivity() }
    fun pointerMoved(at: Offset?) {
        val counts = pointer.counts(at, controls.visible)
        val holder = discNow ?: return if (counts) controls.show() else Unit
        root[0]?.takeIf { it.isAttached && at != null }?.let { holder.onPoint(at!!, it.size, false) }
        if (counts) showExit()
    }

    // Held up while a menu is open and while the host has a layer over the player: timing out
    // under one disposes the control it was opened from, and closing it then restored focus to
    // a node that no longer existed. Five seconds on a TV, the Media3 default: every press
    // restarts the clock, so a longer window only leaves chrome on the picture.
    LaunchedEffect(controls.interactions, isPlaying, menu, overlaid) {
        if (isPlaying && menu == null && !overlaid) {
            delay(if (tv) 5000 else 4000)
            controls.hide()
        }
    }

    // A headset, the notification or the lock screen pauses through the media session,
    // and the picture stopped with nothing on it to resume from.
    val pausedForThem = paused && !(disc != null && disc.paused && disc.hasInput)
    LaunchedEffect(pausedForThem) {
        if (pausedForThem) controls.show()
    }

    // The picture may not survive the app being away: with the controls tapped off as well,
    // coming back to a paused title was a black screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (pausedForThem) controls.show()
    }

    var skipBurst by remember { mutableStateOf<SkipBurst?>(null) }
    LaunchedEffect(skipBurst) {
        if (skipBurst != null) {
            delay(SkipBurstWindowMs)
            skipBurst = null
        }
    }
    fun skipTaps(forward: Boolean, taps: Int) {
        val burst = skipBurst?.takeIf { it.forward == forward } ?: SkipBurst(forward, anchorMs = positionNow.value, taps = 0)
        val next = burst.copy(taps = burst.taps + taps)
        skipBurst = next
        onSeekNow(next.targetMs.coerceIn(0, durationNow))
    }
    fun step(byMs: Long) = onSeekNow((positionNow.value + byMs).coerceIn(0, durationNow.coerceAtLeast(0)))
    fun stepBack(shift: Boolean) = step(if (shift) -MinuteMs else -TapSkipMs)
    fun stepAhead(shift: Boolean) {
        val past = onSeekPastEnd
        if (past != null && positionNow.value >= (range?.liveMs ?: durationNow) - PastEndSlackMs) past()
        else step(if (shift) MinuteMs else TapSkipMs)
    }

    LaunchedEffect(Unit) { surfaceFocus.requestFocus() }

    // The bar is where a remote spends the watch: LEFT and RIGHT are step back and step
    // forward the moment the controls appear, which is what every TV player does. A tune with
    // nothing to seek in opens on the first button instead.
    val seekBarTakesDpad = !touch && range?.seekable != false && (durationMs > 0 || onSeekPastEnd != null)

    // A closed menu gives focus back to the button that opened it: the viewer was just
    // talking to that control.
    val lastMenu = remember { arrayOfNulls<PlayerMenu>(1) }
    LaunchedEffect(menu) {
        val closed = lastMenu[0]
        lastMenu[0] = menu
        if (menu != null || closed == null || touch || !controls.visible) return@LaunchedEffect
        repeat(EntryFocusFrames) {
            if (runCatching { buttonFocus[closed.key]?.requestFocus() }.getOrNull() == true) return@LaunchedEffect
            withFrameNanos { }
        }
    }

    var dragged by remember { mutableStateOf<DragKind?>(null) }
    val detent = remember { VolumeDetent() }
    var scrub by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var hintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(sideGestures?.showHint, disc?.hasInput) {
        hintVisible = sideGestures?.showHint == true && disc?.hasInput != true
        delay(1500)
        hintVisible = false
    }

    val sound = SoundOptions(
        subtitleTracks, selectedSubtitleTrack, onSelectSubtitleTrack, onFindSubtitles, subtitleTiming,
        audioTracks, selectedAudioTrack, onSelectAudioTrack, evenVolume,
    )
    val picture = PictureOptions(playbackSpeed, onSetPlaybackSpeed, shapes, shape, onSetShape, trimBars)
    fun menuAction(menu: PlayerMenu, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, trailing: Boolean, shortWord: String = label) =
        PlayerAction(menu.key, label, icon, onClick = { controls.toggle(menu) }, trailing = trailing, shortWord = shortWord)

    val row = buildList {
        if (tv && live?.behind != null && !live.edgeTaken) add(PlayerAction("live", "Go live", Icons.Rounded.FiberManualRecord, live.onGoLive, tint = colors.live))
        addAll(actions.filterNot { it.trailing })
        if (chapters.isNotEmpty()) add(menuAction(PlayerMenu.Chapters, "Chapters", Icons.Outlined.ViewCarousel, trailing = false))
        if (sound.any) add(menuAction(PlayerMenu.Sound, "Subtitles and sound", Icons.Outlined.Subtitles, trailing = true, shortWord = if (sound.hasSubtitles) "Subtitles" else "Sound"))
        add(menuAction(PlayerMenu.Picture, picture.title, Icons.Outlined.Tune, trailing = true, shortWord = "Picture"))
        addAll(actions.filter { it.trailing })
        if (more.isNotEmpty()) add(menuAction(PlayerMenu.More, "More", Icons.Outlined.MoreHoriz, trailing = true))
    }

    suspend fun focusEntry() {
        // AnimatedVisibility has not composed the controls yet on the frame the flag flips, and
        // a request issued before its target is laid out is dropped without complaint. So it is
        // repeated until the bar reports that it took it.
        repeat(EntryFocusFrames) {
            if (!seekBarTakesDpad) {
                if (runCatching { playPauseFocus.requestFocus() }.getOrDefault(false)) return
                withFrameNanos { }
                return@repeat
            }
            runCatching { seekBarFocus.requestFocus() }
            withFrameNanos { }
            if (seekBarFocused) return
        }
        if (seekBarTakesDpad && !seekBarFocused) runCatching { playPauseFocus.requestFocus() }
    }

    val focusManager = LocalFocusManager.current
    val pressNow by rememberUpdatedState { key: Key, shift: Boolean ->
        when {
            !controls.visible || overlaid -> Unit
            key in ActivateKeys -> if (controls.menu == null) {
                if (seekBarFocused) onPlayPause() else row.firstOrNull { it.key == lastButton && it.enabled }?.onClick?.invoke()
            }
            seekBarFocused && key == Key.DirectionLeft -> stepBack(shift)
            seekBarFocused && key == Key.DirectionRight -> stepAhead(shift)
            else -> focusManager.moveFocus(
                when (key) { Key.DirectionUp -> FocusDirection.Up; Key.DirectionDown -> FocusDirection.Down; Key.DirectionLeft -> FocusDirection.Left; else -> FocusDirection.Right },
            )
        }
    }

    // The controls leave composition when they auto-hide, taking whatever held focus with
    // them, and the fade back in restores no one — a remote was left pressing keys at a
    // player that had stopped listening. Park focus on the root while they are away and
    // hand it back when they return. A prompt takes that parked focus instead, so OK on the
    // picture is the skip the viewer is looking at.
    val prompted = prompt != null && !loading && !overlaid
    // Over a clear picture no control opened that layer, so nothing else takes focus back when it goes.
    val pictureCovered = overlaid && !controlsVisible
    LaunchedEffect(controlsVisible, loading, seekBarTakesDpad, prompted, pictureCovered) {
        if (pictureCovered) return@LaunchedEffect
        if (!controlsVisible || loading) {
            keysAhead.forget()
            if (prompted) {
                repeat(EntryFocusFrames) {
                    runCatching { promptFocus.requestFocus() }
                    withFrameNanos { }
                    if (promptFocused) return@LaunchedEffect
                }
            }
            runCatching { surfaceFocus.requestFocus() }
            return@LaunchedEffect
        }
        if (controls.menu == null) focusEntry()
        keysAhead.land { key, shift -> pressNow(key, shift) }
    }

    fun Modifier.surfaceKeys(): Modifier = onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
        val hidden = !controls.visible
        if (event.key == Key.Escape || event.key == Key.Back) {
            if (controls.menu != null) controls.closeMenu() else onBackKey()
            return@onKeyEvent true
        }
        val forDisc = discNow?.let { discKey(event.key)?.to(it) }
        if (forDisc != null) {
            forDisc.second.onKey(forDisc.first)
            return@onKeyEvent true
        }
        controls.show()
        // Arrows only seek while the surface itself holds focus. Consuming them
        // unconditionally here would swallow every D-pad move a control below
        // needs to hand focus to its neighbour.
        when {
            event.key == Key.Spacebar -> { onPlayPause(); true }
            volume != null && (surfaceFocused || promptFocused || seekBarFocused) && (event.key == Key.DirectionUp || event.key == Key.DirectionDown) -> {
                volume.onVolume((volume.volume + if (event.key == Key.DirectionUp) VolumeStep else -VolumeStep).coerceIn(0f, 1f)); true
            }
            // The prompt stands in for the picture while it holds the parked focus:
            // its own OK is the skip, and the arrows still seek.
            !surfaceFocused && !promptFocused -> false
            // On a remote, OK over a clear picture only brings the controls up.
            event.key == Key.Enter && !(tv && hidden) -> { onPlayPause(); true }
            event.key == Key.DirectionLeft -> { stepBack(event.isShiftPressed); true }
            event.key == Key.DirectionRight -> { stepAhead(event.isShiftPressed); true }
            event.key == Key.MoveHome && !tv -> { onSeekNow(0); true }
            event.key == Key.MoveEnd && !tv -> { onSeekNow(durationNow); true }
            else -> false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { root[0] = it }
            .focusRequester(surfaceFocus)
            .onFocusChanged { surfaceFocused = it.isFocused }
            .onPreviewKeyEvent { tv && controls.visible && !loading && !overlaid && controls.menu == null && !keysAhead.landed && keysAhead.hold(it) }
            .surfaceKeys()
            .focusable()
            .pointerInput(chrome) {
                fun inside(at: Offset) = startsInside(at, size.width.toFloat(), size.height.toFloat(), DeadEdge.toPx())
                detectTapGestures(
                    onTap = { at ->
                        if (loadingNow) {
                            exitVisible = !exitVisible
                            controls.interactions++
                            return@detectTapGestures
                        }
                        if (controls.menu != null) {
                            controls.closeMenu()
                            return@detectTapGestures
                        }
                        if (skipBurst != null) {
                            skipTaps(forward = at.x > size.width / 2, taps = 1)
                            return@detectTapGestures
                        }
                        // A finger has no hover, so while playing the sides are its way to the
                        // controls without pausing.
                        if (chrome == PlayerChrome.Pointer || touch && inside(at) && (pausedNow || inMiddle(at.x, size.width))) {
                            onPlayPauseNow()
                            controls.show()
                        } else if (controls.visible) {
                            controls.hide()
                        } else {
                            controls.show()
                        }
                        surfaceFocus.requestFocus()
                    },
                    onDoubleTap = { at ->
                        if (touch && !inside(at)) return@detectTapGestures
                        if (touch && inMiddle(at.x, size.width)) {
                            onPlayPauseNow()
                            controls.show()
                            return@detectTapGestures
                        }
                        val forward = at.x > size.width / 2
                        skipTaps(forward, taps = if (skipBurst?.forward == forward) 2 else 1)
                    },
                )
            }
            .swipesAreNoTaps()
            .then(
                if (!touch) Modifier.pointerInput(Unit) { watchMouse { pointerMoved(it) } }
                else Modifier.pointerInput(Unit) {
                    detectPlayerDrags(
                        onStart = { kind ->
                            val config = sideGesturesNow
                            when {
                                loadingNow || config == null || controls.menu != null -> false
                                kind == DragKind.Sideways && config.onSwipeChannel == null && durationNow <= 0 -> false
                                else -> { dragged = kind; true }
                            }
                        },
                        onDrag = { kind, total, moved ->
                            val config = sideGesturesNow ?: return@detectPlayerDrags
                            val up = -moved.y / (size.height * 0.7f)
                            when (kind) {
                                DragKind.Brightness -> config.onBrightnessChange((config.brightness() + up).coerceIn(0f, 1f))
                                DragKind.Volume -> config.onVolumeChange(detent.drag(config.volume, up * config.maxVolume, config.maxVolume))
                                DragKind.Sideways -> if (config.onSwipeChannel == null) {
                                    val from = scrub?.first ?: positionNow.value
                                    scrub = from to scrubTarget(from, total.x / size.width, durationNow)
                                }
                            }
                        },
                        onEnd = { kind, total ->
                            dragged = null
                            detent.release()
                            scrub?.let { onSeekNow(it.second) }
                            scrub = null
                            if (kind == DragKind.Sideways && kotlin.math.abs(total.x) > 48.dp.toPx()) sideGesturesNow?.onSwipeChannel?.invoke(total.x < 0)
                        },
                        onCancel = { dragged = null; scrub = null; detent.release() },
                    )
                },
            )
            // Inside the player's own gestures, so a press on a disc's menu never reaches them.
            .then(
                if (!discHolds) Modifier else Modifier.pointerInput(Unit) {
                    detectTapGestures { at ->
                        discNow?.onPoint(at, size, true)
                        showExit()
                    }
                }.swipesAreNoTaps(),
            ),
    ) {
        sideGestures?.let { SideMeters(it, dragged, hintVisible && !discHolds, EdgeGutter, colors) }
        scrub?.let { (from, to) -> ScrubReadout(from, to, durationMs, thumbnailPreview, colors) }
        skipBurst?.let { SkipBurstReadout(it, colors) }

        AnimatedVisibility(
            visible = controlsVisible && !loading && scrub == null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize(),
        ) {
            // A veiled transport stays composed: it is what focus comes back to.
            Box(Modifier.fillMaxSize().then(if (veiled) Modifier.graphicsLayer { alpha = 0f } else Modifier)) {
                val inTheWay = touch && menu != null && menu != PlayerMenu.Chapters
                if (touch && menu == null) {
                    EdgeButtons(
                        onStepChannel = onStepChannel,
                        canSeek = range?.seekable != false && durationMs > 0,
                        onStep = { step(it); controls.show() },
                        colors = colors,
                    )
                }
                if (!tv) TopRow(colors, onBack, touch, focusDecoration, Modifier.align(Alignment.TopCenter).topScrim(colors.scrim), middle = {
                    if (touch) PhoneTitle(title, subtitle, aside, heading, colors, Modifier.weight(1f).padding(horizontal = 6.dp)) else Spacer(Modifier.weight(1f))
                }) { if (!inTheWay) topEndControls() }

                // Under the rest: a tall menu's shade reaches past it, over the top row.
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).zIndex(-1f).fillMaxWidth().bottomScrim(colors.scrim).windowInsetsPadding(playerChromeInsets)) {
                    val wide = maxWidth >= 900.dp
                    Column(Modifier.fillMaxWidth().padding(horizontal = gutter(chrome)).padding(bottom = if (touch) 10.dp else if (tv) 27.dp else 20.dp)) {
                        val stretchOf = { index: Int -> chapterStretch(chapters, index, durationMs) }
                        val bar: @Composable (Modifier) -> Unit = { focus ->
                            val raised = if (menu == PlayerMenu.Chapters) (litChapter ?: chapterAt(chapters, position.value))?.let(stretchOf) else null
                            PlayerBar(
                                position = position, durationMs = durationMs, range = range,
                                seekingTo = { seekingTo },
                                onSeek = { seekingTo = null; onSeek(it) },
                                onSeeking = { seekingTo = it; controls.show() },
                                onHover = { fraction ->
                                    hoverFraction = fraction
                                    if (fraction != null) {
                                        pointerMoved(null)
                                        if (menu == PlayerMenu.Chapters) litChapter = chapterAt(chapters, (fraction * durationMs).toLong())
                                    }
                                },
                                chapterMarkers = chapterMarkers, regions = regions, lit = raised,
                                chrome = chrome, colors = colors, focusDecoration = focus,
                                onPastEnd = onSeekPastEnd, onActivate = onPlayPauseNow.takeUnless { touch },
                            )
                        }
                        val chapterCards: @Composable () -> Unit = {
                            val playing = rememberPlayingChapter(chapters, position)
                            ChapterStrip(
                                chapters, playing, lit = litChapter ?: playing, onLit = { litChapter = it },
                                onSelect = { onSeek(it.startMs); if (tv) controls.closeMenu() else controls.show() },
                                thumbnail = chapterThumbnail, chrome = chrome, colors = colors, focus = focusDecoration,
                            )
                        }

                        if (tv && menu != null) {
                            when (menu) {
                                PlayerMenu.Sound -> TvSoundMenu(sound, colors, focusDecoration) { controls.closeMenu() }
                                PlayerMenu.Picture -> TvPictureMenu(picture, colors, focusDecoration)
                                PlayerMenu.More -> TvMoreMenu(more, playingLine, colors, focusDecoration)
                                PlayerMenu.Chapters -> TvMenuStrip("Chapters", "Play from here", colors) {
                                    chapterCards()
                                    bar(Modifier)
                                }
                            }
                            return@Column
                        }

                        val shownPrompt = prompt?.let { show -> @Composable { show(Modifier.focusRequester(promptFocus).onFocusChanged { promptFocused = it.hasFocus }, true) } }
                        if (menu == PlayerMenu.Chapters) chapterCards()
                        else if (!touch) InfoBlock(title, subtitle, aside, heading, chrome, colors, shownPrompt)
                        else if (!inTheWay && shownPrompt != null) Box(Modifier.align(Alignment.End)) { shownPrompt() }
                        notice?.let { Notice(it, colors) }

                        val preview = seekingTo ?: hoverFraction
                        // A disc's menu has no length to seek in.
                        if (disc?.hasInput == true) Spacer(Modifier.height(12.dp))
                        else Box(Modifier.fillMaxWidth()) {
                            bar(
                                // Down returns to the button last used, or to the one reached
                                // for most; never to whichever sits under the playhead.
                                Modifier.focusProperties {
                                    val key = lastButton?.takeIf { last -> row.any { it.key == last && it.enabled } } ?: if (sound.any) PlayerMenu.Sound.key else PlayerMenu.Picture.key
                                    if (tv) buttonFocus[key]?.let { down = it }
                                }.focusRequester(seekBarFocus)
                                    .onFocusChanged { seekBarFocused = it.isFocused }
                                    .then(focusDecoration("seek")),
                            )
                            if (preview != null && menu != PlayerMenu.Chapters) BarPreview(preview, range, durationMs, chapters, thumbnailPreview, colors)
                        }
                        ControlRow(
                            actions = row,
                            chosen = menu?.key,
                            chrome = chrome,
                            colors = colors,
                            leftAligned = tv,
                            buttonModifier = { key ->
                                val requester = buttonFocus.getOrPut(key) { FocusRequester() }
                                val able = row.filter { it.enabled }
                                Modifier
                                    .focusRequester(requester)
                                    .onFocusChanged { if (it.isFocused) lastButton = key }
                                    // Round the ends, or everything left of where Down lands is a walk back.
                                    .focusProperties {
                                        if (tv && key == able.last().key) buttonFocus[able.first().key]?.let { right = it }
                                        if (tv && key == able.first().key) buttonFocus[able.last().key]?.let { left = it }
                                    }
                                    .then(if (tv && key == able.first().key) Modifier.focusRequester(playPauseFocus) else Modifier)
                                    .then(focusDecoration("ctrl.$key"))
                                    .onGloballyPositioned { at -> root[0]?.takeIf { it.isAttached && at.isAttached }?.let { buttonAt[key] = it.localBoundingBoxOf(at, clipBounds = false) } }
                            },
                            modifier = Modifier.fillMaxWidth().focusGroup(),
                            end = {
                                if (tv) TvStateNote(paused, live, colors, focusDecoration)
                                if (chrome != PlayerChrome.Pointer) return@ControlRow
                                val size = rowSize(chrome)
                                if (wide && onStepChannel != null) {
                                    RoundButton("Channel above", Icons.Outlined.KeyboardArrowUp, { onStepChannel(-1) }, colors, size.height, size.icon, focusDecoration("channelup"), named = true)
                                    RoundButton("Channel below", Icons.Outlined.KeyboardArrowDown, { onStepChannel(1) }, colors, size.height, size.icon, focusDecoration("channeldown"), named = true)
                                }
                                volume?.let { VolumeButton(it, colors, size, focusDecoration("volume")) }
                                onToggleFullscreen?.let { toggle ->
                                    RoundButton(
                                        if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                        if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                        { toggle(); controls.show() }, colors, size.height, size.icon, focusDecoration("fullscreen"), named = true,
                                    )
                                }
                            },
                        ) {
                            if (!tv) {
                                PlayButton(isPlaying, colors, 52.dp, Modifier.focusRequester(playPauseFocus).then(focusDecoration("playpause"))) { onPlayPause(); controls.show() }
                                RowGap()
                            }
                            if (chrome == PlayerChrome.Pointer && range?.seekable != false && durationMs > 0) {
                                RoundButton("Back 10 seconds", Icons.Outlined.Replay10, { step(-TapSkipMs); controls.show() }, colors, 44.dp, 24.dp, focusDecoration("rewind"), named = true)
                                RoundButton("Forward 10 seconds", Icons.Outlined.Forward10, { step(TapSkipMs); controls.show() }, colors, 44.dp, 24.dp, focusDecoration("forward"), named = true)
                            }
                            if (!tv && live != null) LiveNote(live, chrome, colors, focusDecoration)
                        }
                    }
                }
                val anchor = menu?.let { buttonAt[it.key] }
                if (!tv && menu != null && menu != PlayerMenu.Chapters && anchor != null) {
                    AboveButton(anchor, gutter(chrome), colors, Modifier.fillMaxSize()) {
                        when (menu) {
                            PlayerMenu.Sound -> if (touch) PhoneSoundMenu(sound, colors) else DesktopSoundMenu(sound, colors, focusDecoration)
                            PlayerMenu.Picture -> if (touch) PhonePictureMenu(picture, colors) else DesktopPictureMenu(picture, colors, focusDecoration)
                            else -> if (touch) PhoneMoreMenu(more, playingLine, colors) else DesktopMoreMenu(more, playingLine, colors, focusDecoration)
                        }
                    }
                }
            }
        }

        BrandingOverlay(visible = !pictureShown, logoUrl = logoUrl, title = title, colors = colors)

        if (touch && discHolds && remoteShown) DiscRemote(disc, colors, remoteOffset, onHide = { remoteShown = false })

        AnimatedVisibility(
            visible = (loading || discHolds) && exitVisible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                // Over the disc's own drawing, or the film's art: nothing darkens those for the buttons.
                val fill = colors.scrim.copy(alpha = 0.55f)
                if (!tv) TopRow(colors, onBack, touch, focusDecoration, Modifier.align(Alignment.TopCenter), fill, middle = { Spacer(Modifier.weight(1f)) }) {
                    Row(Modifier.background(fill, RoundedCornerShape(50)), verticalAlignment = Alignment.CenterVertically) {
                        if (discHolds) PillButton("Player controls", { controls.show() }, colors, rowSize(chrome), focusDecoration("playercontrols"), Icons.Outlined.PlayCircle, fill = Color.Transparent)
                        if (touch && discHolds && !remoteShown) RoundButton("Show remote", Icons.Outlined.SettingsRemote, { remoteShown = true }, colors, 48.dp, 24.dp)
                        topEndControls()
                    }
                }
            }
        }

        if (prompted && !controlsVisible) {
            Box(
                Modifier.align(Alignment.BottomEnd).windowInsetsPadding(playerChromeInsets)
                    .padding(end = gutter(chrome), bottom = if (touch) 22.dp else 36.dp),
            ) { prompt?.invoke(Modifier.focusRequester(promptFocus).onFocusChanged { promptFocused = it.hasFocus }, false) }
        }
    }
}

private const val MinuteMs = 60_000L
private const val VolumeStep = 0.05f
private val EdgeGutter = 20.dp

private fun gutter(chrome: PlayerChrome): Dp = when (chrome) {
    PlayerChrome.Touch -> EdgeGutter
    PlayerChrome.Pointer -> 28.dp
    PlayerChrome.Tv -> 36.dp
}

/** Moves only when playback crosses into another chapter, not with every tick of the clock. */
@Composable
private fun rememberPlayingChapter(chapters: List<OverlayChapter>, position: StateFlow<Long>): Int? {
    val ms = position.collectAsState()
    val playing by remember(chapters, position) { derivedStateOf { chapterAt(chapters, ms.value) } }
    return playing
}

@Composable
private fun TopRow(
    colors: PlayerColors,
    onBack: () -> Unit,
    touch: Boolean,
    focus: ControlFocus,
    modifier: Modifier,
    fill: Color = Color.Transparent,
    middle: @Composable RowScope.() -> Unit,
    end: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().windowInsetsPadding(playerChromeInsets).padding(horizontal = if (touch) EdgeGutter - 8.dp else 18.dp, vertical = if (touch) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton("Back", Icons.AutoMirrored.Outlined.ArrowBack, onBack, colors, 48.dp, 24.dp, focus("back"), fill = fill, named = true)
        middle()
        end()
    }
}

@Composable
private fun BoxScope.EdgeButtons(onStepChannel: ((Int) -> Unit)?, canSeek: Boolean, onStep: (Long) -> Unit, colors: PlayerColors) {
    val fill = colors.scrim.copy(alpha = 0.55f)
    Box(Modifier.align(Alignment.CenterStart).windowInsetsPadding(playerChromeInsets).padding(start = EdgeGutter)) {
        if (canSeek) RoundButton("Back 10 seconds", Icons.Outlined.Replay10, { onStep(-TapSkipMs) }, colors, 48.dp, 26.dp, fill = fill)
    }
    Column(Modifier.align(Alignment.CenterEnd).windowInsetsPadding(playerChromeInsets).padding(end = EdgeGutter)) {
        if (onStepChannel != null) {
            Column(Modifier.background(fill, RoundedCornerShape(24.dp))) {
                RoundButton("Channel above", Icons.Outlined.KeyboardArrowUp, { onStepChannel(-1) }, colors, 48.dp, 26.dp)
                RoundButton("Channel below", Icons.Outlined.KeyboardArrowDown, { onStepChannel(1) }, colors, 48.dp, 26.dp)
            }
        } else if (canSeek) RoundButton("Forward 10 seconds", Icons.Outlined.Forward10, { onStep(TapSkipMs) }, colors, 48.dp, 26.dp, fill = fill)
    }
}

@Composable
private fun StateNote(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, colors: PlayerColors, tint: Color = colors.primary, iconSize: Dp = 18.dp) {
    Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.primary, maxLines = 1)
    }
}

/** Both notes always take their room: the row turns to icons when it runs short, and pausing must not be what does it. */
@Composable
private fun TvStateNote(paused: Boolean, live: LiveStanding?, colors: PlayerColors, focus: ControlFocus) {
    val unseen = Modifier.alpha(0f).clearAndSetSemantics {}
    Box(contentAlignment = Alignment.CenterEnd) {
        if (live != null) Box(if (paused) unseen else Modifier) { LiveNote(live, PlayerChrome.Tv, colors, focus) }
        Box(if (paused) Modifier else unseen) { StateNote("Paused", Icons.Outlined.Pause, colors) }
    }
}

@Composable
private fun LiveNote(live: LiveStanding, chrome: PlayerChrome, colors: PlayerColors, focus: ControlFocus) {
    val size = rowSize(chrome)
    when {
        live.edgeTaken -> PillButton("Live is paused", {}, colors, size, enabled = false)
        live.behind == null -> StateNote("LIVE", Icons.Rounded.FiberManualRecord, colors, colors.live, 14.dp)
        chrome != PlayerChrome.Tv -> PillButton("Go live", live.onGoLive, colors, size, focus("live"), Icons.Rounded.FiberManualRecord, tint = colors.live, after = live.behind)
    }
}

/** What the bar would land on, over the place it points at. */
@Composable
private fun BoxScope.BarPreview(
    fraction: Float,
    range: BarRange?,
    durationMs: Long,
    chapters: List<OverlayChapter>,
    thumbnail: (@Composable (Float) -> Unit)?,
    colors: PlayerColors,
) {
    val ms = range?.atFraction(fraction) ?: (fraction * durationMs).toLong()
    Layout(
        content = {
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).background(colors.raised).padding(bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (thumbnail != null) Box(Modifier.padding(bottom = 5.dp)) { thumbnail(if (durationMs > 0) (ms.toFloat() / durationMs).coerceIn(0f, 1f) else 0f) }
                val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                chapterAt(chapters, ms)?.let { Text(chapters[it].title, style = style, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 280.dp).padding(horizontal = 10.dp)) }
                if (range == null) Text(formatTime(ms), style = style, color = colors.primary, modifier = Modifier.padding(horizontal = 10.dp))
            }
        },
        modifier = Modifier.matchParentSize(),
    ) { measurables, constraints ->
        val card = measurables.single().measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = (fraction * constraints.maxWidth).toInt() - card.width / 2
            card.place(x.coerceIn(0, (constraints.maxWidth - card.width).coerceAtLeast(0)), -card.height - 4.dp.roundToPx())
        }
    }
}

private fun inMiddle(x: Float, width: Int) = x in width / 3f..width * 2 / 3f
