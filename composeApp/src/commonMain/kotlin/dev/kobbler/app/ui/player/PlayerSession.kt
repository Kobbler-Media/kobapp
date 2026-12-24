package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackLifecycle
import dev.kobbler.app.platform.PlaybackTimeline
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal const val VIDEO_SKIP_MS = 10_000L

/** What a title needs going on around it while it fills the screen, none of which is drawn. */
@Composable
internal fun PlayerSessionEffects(
    player: Player,
    state: GlobalPlayerState,
    api: KobblerApi,
    formFactor: FormFactor,
    mediaId: String,
    mediaType: String,
    seekPlayerTo: (Long) -> Unit,
) {
    // A failed start leaves the player up under its error panel, for the retry; the panel
    // and the screen it is dismissed to belong in whatever way the phone is held.
    val holdsLandscape = state.loadingError == null
    DisposableEffect(holdsLandscape) {
        PlaybackLifecycle.setFullscreenMode(holdsLandscape)
        onDispose { PlaybackLifecycle.setFullscreenMode(false) }
    }
    DisposableEffect(Unit) {
        onDispose {
            PlaybackLifecycle.setBrightnessLock(-1f)
            PlaybackLifecycle.setKeepScreenOn(false)
            PictureInPicture.disarm()
        }
    }

    // Auto-PiP follows playback rather than the player being on screen. Tied to
    // composition, leaving the app with a paused title shrank it into a PiP window that
    // was not playing anything — there is nothing for a picture-in-picture to show, and
    // no way back to the full player except through it.
    LaunchedEffect(player) {
        player.isPlaying.collect { PictureInPicture.follow(formFactor, it) }
    }
    LaunchedEffect(player) {
        holdScreenWhilePlaying(player.isPlaying, setKeepScreenOn = PlaybackLifecycle::setKeepScreenOn)
    }

    // The controls are left wired on dispose: playback carries on in the mini player, and
    // the notification is the only transport it has. So every callback that launches has
    // to do it somewhere that outlives this composable — a shrink to the mini player
    // cancelled `scope`, and a notification Stop then cleared the UI and left the
    // session running on the server.
    DisposableEffect(player, mediaId) {
        val controlScope = state.teardownScope
        PlaybackLifecycle.setPlayer(player)
        PlaybackLifecycle.setControls(
            onPlayPause = { state.togglePlayback(player, api, controlScope) },
            onSkipForward = { seekPlayerTo((player.currentMs.value + VIDEO_SKIP_MS).coerceAtMost(player.durationMs.value)) },
            onSkipBack = { seekPlayerTo((player.currentMs.value - VIDEO_SKIP_MS).coerceAtLeast(0)) },
            onStop = {
                val pos = state.timeline.toAbsoluteMs(player.currentMs.value)
                if (pos > 5000) {
                    controlScope.launch { state.reportProgress(api, mediaType, mediaId, pos) }
                }
                state.stop(player, api, controlScope)
            },
            timeline = PlaybackTimeline(
                positionMs = { state.timeline.toAbsoluteMs(player.currentMs.value) },
                durationMs = { state.timeline.absoluteDurationMs(player.durationMs.value) },
                seekTo = { ms -> seekPlayerTo(state.timeline.toPlayerMs(ms)) },
                skipBackMs = VIDEO_SKIP_MS,
                skipForwardMs = VIDEO_SKIP_MS,
                next = { state.onSkipNext },
                previous = { state.onSkipPrevious },
            ),
        )
        onDispose { }
    }

    LaunchedEffect(player, mediaId) {
        player.isPlaying.collectLatest { playing ->
            while (true) {
                val (vw, vh) = player.videoSize.value
                PlaybackLifecycle.updateNowPlaying(
                    title = state.title,
                    subtitle = state.subtitle ?: "",
                    coverUrl = state.posterUrl ?: "",
                    isPlaying = playing,
                    currentMs = state.timeline.toAbsoluteMs(player.currentMs.value),
                    durationMs = state.timeline.absoluteDurationMs(player.durationMs.value),
                    isAudioOnly = false,
                    videoWidth = vw,
                    videoHeight = vh,
                )
                // Paused position doesn't move: push once, then idle until playback resumes.
                if (!playing) return@collectLatest
                delay(1000)
            }
        }
    }

    // A debrid stream is analysed while it plays, so a session that started with no
    // segments and no thumbnails is the normal case. Its events are addressed to the
    // session rather than a file id — there is no library file behind it.
    LaunchedEffect(state.isDebrid, state.sessionId) {
        if (!state.isDebrid) return@LaunchedEffect
        val sid = state.sessionId ?: return@LaunchedEffect
        api.debridSessionEvents(sid).collect { frame ->
            // Guarded whole: the key does not change for the life of the session, so an
            // unexpected payload would otherwise end the collector for good.
            runCatching { applyDebridSessionFrame(state, api, sid, frame, player) }
        }
    }

    // One library stream serves two listeners, so a title holds one connection, not two.
    //
    // Skip detection finishes minutes after a file is ingested and people press play
    // the moment the episode appears, so a session routinely fetches its segments before
    // they exist and then holds that empty list for the whole watch. The server pushes
    // them when they land; adopt the ones addressed to this file.
    //
    // Cross-device handoff: learn where this title stands on open and on every episode
    // change, then listen. Each reconnect re-asks, because the save that matters most is
    // the one made while this device was asleep. See PlaybackHandoff.kt.
    LaunchedEffect(mediaId, mediaType) {
        val handsOff = mediaType == "movie" || mediaType == "episode"
        if (!handsOff) snapshotFlow { state.fileId }.first { it != null }
        val isPlayingNow = { player.isPlaying.value }
        val secondsNow = { (state.timeline.toAbsoluteMs(player.currentMs.value) / 1000).toInt() }
        var connectedOnce = false
        api.libraryEvents().collect { frame ->
            // Guarded whole: the key does not change for the life of the title, so one frame
            // in an unexpected shape would otherwise take the collector down for good.
            runCatching {
                when (frame.kind) {
                    "skip_segments_ready" -> {
                        val fileId = state.fileId ?: return@runCatching
                        if (frame.data["file_id"]?.jsonPrimitive?.contentOrNull != fileId) return@runCatching
                        val segments = frame.data["segments"] ?: return@runCatching
                        // Detection is season-scoped, so this fires for every sibling episode
                        // too — the file id filter above keeps someone else's segments out.
                        val parsed = api.decodeSkipSegments(segments)
                        if (parsed.isNotEmpty()) state.skipSegments = parsed
                    }
                    dev.kobbler.app.data.STREAM_CONNECTED -> if (handsOff) {
                        state.syncHandoff(api, baseline = !connectedOnce, isPlayingNow, secondsNow)
                        connectedOnce = true
                    }
                    "watch_progress" -> if (handsOff) {
                        api.decodeWatchProgress(frame.data)?.let {
                            state.considerHandoff(it, isPlayingNow(), secondsNow())
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(state.sessionId, state.thumbnailsUrl) {
        val sid = state.sessionId ?: return@LaunchedEffect
        if (state.thumbnailsUrl != null) return@LaunchedEffect
        awaitThumbnails(probe = { api.checkThumbnailsReady(sid) })?.let { state.thumbnailsUrl = it }
    }
}
