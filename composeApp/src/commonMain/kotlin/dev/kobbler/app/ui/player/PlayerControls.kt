package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobplayer.TrackInfo
import dev.kobbler.kobplayer.ui.BarRange
import dev.kobbler.kobplayer.ui.DiscControls
import dev.kobbler.kobplayer.ui.LiveStanding
import dev.kobbler.kobplayer.ui.MenuToggle
import dev.kobbler.kobplayer.ui.MoreItem
import dev.kobbler.kobplayer.ui.OverlayChapter
import dev.kobbler.kobplayer.ui.PictureShape
import dev.kobbler.kobplayer.ui.PlayerAction
import dev.kobbler.kobplayer.ui.PlayerChrome
import dev.kobbler.kobplayer.ui.PlayerColors
import dev.kobbler.kobplayer.ui.PlayerControlsState
import dev.kobbler.kobplayer.ui.PlayerHeading
import dev.kobbler.kobplayer.ui.SeekBarRegion
import dev.kobbler.kobplayer.ui.SideGestureConfig
import dev.kobbler.kobplayer.ui.StartStatus
import dev.kobbler.kobplayer.ui.SubtitleTiming
import dev.kobbler.kobplayer.ui.VideoPlayerOverlay
import dev.kobbler.kobplayer.ui.VolumeControl
import kotlinx.coroutines.flow.StateFlow

fun FormFactor.playerChrome(): PlayerChrome = when (this) {
    FormFactor.Phone -> PlayerChrome.Touch
    FormFactor.Desktop -> PlayerChrome.Pointer
    FormFactor.TV -> PlayerChrome.Tv
}

/** The theme's colours as the player uses them. [scrim] is the dark the picture's own colour is laid into. */
@Composable
fun playerColors(accent: Color = KobappTheme.accent, scrim: Color? = null): PlayerColors {
    val k = KobappTheme.colors
    return remember(k, accent, scrim) {
        PlayerColors(
            primary = k.textHi,
            primaryDim = k.textMd,
            primaryFaint = k.textLo,
            accent = k.action,
            alert = k.err,
            live = k.accLive,
            seekBarActive = accent,
            seekBarInactive = k.textHi.copy(alpha = 0.18f),
            menuBackground = k.elev1,
            raised = k.elev2,
            onPrimary = k.bg,
            scrim = scrim ?: k.bg,
        )
    }
}

@Composable
fun PlayerOverlay(
    title: String,
    subtitle: String? = null,
    aside: String? = null,
    heading: PlayerHeading? = null,
    notice: String? = null,
    logoUrl: String? = null,
    isPlaying: Boolean,
    paused: Boolean = false,
    position: StateFlow<Long>,
    durationMs: Long,
    range: BarRange? = null,
    live: LiveStanding? = null,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onBack: () -> Unit,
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
    playbackSpeed: Float? = 1f,
    onSetPlaybackSpeed: (Float) -> Unit = {},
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
    colors: PlayerColors = playerColors(),
    controls: PlayerControlsState = remember { PlayerControlsState() },
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    pictureShown: Boolean,
    startStatus: StartStatus? = null,
    startBackdrop: (@Composable () -> Unit)? = null,
    thumbnailPreview: (@Composable (seekFraction: Float) -> Unit)? = null,
    chapterThumbnail: (@Composable (startMs: Long) -> Unit)? = null,
    sideGestures: SideGestureConfig? = null,
    onSeekPastEnd: (() -> Unit)? = null,
    overlaid: Boolean = false,
    veiled: Boolean = false,
    prompt: (@Composable (focus: Modifier, compact: Boolean) -> Unit)? = null,
    disc: DiscControls? = null,
    topEndControls: @Composable RowScope.() -> Unit = {},
) {
    val chrome = LocalFormFactor.current.playerChrome()
    // Focus is a remote/keyboard affordance. A phone has neither, and the seek bar being
    // focusable was enough for the platform to hand it focus on open and ring it.
    val touch = chrome == PlayerChrome.Touch
    VideoPlayerOverlay(
        title = title, subtitle = subtitle, aside = aside, heading = heading, notice = notice, logoUrl = logoUrl,
        isPlaying = isPlaying, paused = paused, position = position, durationMs = durationMs, range = range, live = live,
        onPlayPause = onPlayPause, onSeek = onSeek, onBack = onBack, onBackKey = onBackKey,
        onToggleFullscreen = onToggleFullscreen, isFullscreen = isFullscreen, volume = volume,
        audioTracks = audioTracks, selectedAudioTrack = selectedAudioTrack, onSelectAudioTrack = onSelectAudioTrack,
        subtitleTracks = subtitleTracks, selectedSubtitleTrack = selectedSubtitleTrack, onSelectSubtitleTrack = onSelectSubtitleTrack,
        onFindSubtitles = onFindSubtitles, subtitleTiming = subtitleTiming, evenVolume = evenVolume,
        playbackSpeed = playbackSpeed, onSetPlaybackSpeed = onSetPlaybackSpeed,
        shape = shape, onSetShape = onSetShape, trimBars = trimBars,
        chapterMarkers = chapterMarkers, regions = regions, chapters = chapters,
        actions = actions, more = more, playingLine = playingLine, onStepChannel = onStepChannel,
        colors = colors, controls = controls, modifier = modifier,
        loading = loading, pictureShown = pictureShown, startStatus = startStatus, startBackdrop = startBackdrop,
        thumbnailPreview = thumbnailPreview, chapterThumbnail = chapterThumbnail,
        sideGestures = sideGestures, chrome = chrome,
        overlaid = overlaid, veiled = veiled,
        // Touch has the panel's own button and no direction keys to spend.
        onSeekPastEnd = onSeekPastEnd.takeUnless { touch },
        focusDecoration = { key -> if (touch) Modifier else Modifier.focusKey(key) },
        prompt = prompt,
        disc = disc,
        topEndControls = topEndControls,
    )
}
