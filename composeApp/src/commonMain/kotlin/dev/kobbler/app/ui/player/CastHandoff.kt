package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.kobbler.app.data.CastInitSession
import dev.kobbler.app.data.CastMetadata
import dev.kobbler.app.data.ClientCapabilities
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.StreamResolveResult
import dev.kobbler.app.data.castCapabilities
import dev.kobbler.app.data.castContentType
import dev.kobbler.app.data.castMethod
import dev.kobbler.app.data.withPlaybackToken
import dev.kobbler.app.platform.CastEvent
import dev.kobbler.app.platform.CastFeature
import dev.kobbler.app.platform.CastLoad
import dev.kobbler.app.platform.CastSender
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.serialization.json.Json

internal val CastableTypes = setOf("movie", "episode")

/** Encoded for a receiver that reads what it knows and ignores the rest. */
private val castJson = Json { encodeDefaults = true; explicitNulls = true }

/**
 * What to put on the receiver to continue what this device is playing.
 *
 * Null when there is nothing to hand over: a title with no session behind it is either
 * live — which has no receiver-side story — or already gone.
 */
internal suspend fun GlobalPlayerState.castLoad(
    api: KobblerApi,
    capabilities: ClientCapabilities,
    positionSec: Int,
    durationSec: Double,
    playsHls: Boolean = true,
): CastLoad? {
    val ownStreamUrl = lastStreamUrl ?: return null
    val ownSessionId = sessionId ?: return null
    val type = mediaType?.takeIf { it in CastableTypes } ?: return null
    // The receiver calls the API as a client of its own — for the position it saves, the
    // segments it follows and the next episode it fetches — and it holds no login.
    val token = api.castToken() ?: return null
    // This device plays nearly any file as it is, so its own session is rarely one the
    // receiver can open: it gets one of its own, from the same file or the same release.
    val delivery = "progressive".takeUnless { playsHls }
    val own = mediaId?.let { id ->
        val heard = heardAudio(id)
        runCatching {
            if (isDebrid) {
                debridPlayback?.playing?.let { option ->
                    val resolved = api.streamResolve(
                        option = option, mediaType = type, mediaId = id, startTime = positionSec,
                        heard = heard, capabilities = capabilities, delivery = delivery,
                    )
                    (resolved as? StreamResolveResult.Ready)?.session
                }
            } else {
                api.createCastSession(type, id, capabilities, positionSec, heard = heard, delivery = delivery)
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
    }
    val progressiveUrl = own?.progressiveUrl
    val streamUrl = progressiveUrl ?: own?.url ?: ownStreamUrl
    val method = castMethod(own?.method ?: sessionMethod)
    val direct = method == "direct_play"
    val startOffset = own?.serverStartSeconds ?: 0
    val payload = CastInitSession(
        baseUrl = api.apiUrl,
        token = token,
        sessionId = own?.sessionId ?: ownSessionId,
        mediaId = mediaId,
        mediaType = type,
        playlistUrl = streamUrl.takeUnless { direct },
        directUrl = streamUrl.takeIf { direct },
        progressiveUrl = progressiveUrl,
        method = method,
        duration = own?.durationSeconds?.takeIf { it > 0 } ?: durationSec,
        subtitles = own?.subtitles ?: serverSubtitleTracks,
        audioTracks = own?.audioTracks ?: serverAudioTracks,
        thumbnailsUrl = own?.thumbnailsUrl ?: thumbnailsUrl,
        chapters = own?.chapters ?: chapters,
        skipSegments = own?.skipSegments ?: skipSegments,
        capabilities = capabilities,
        metadata = CastMetadata(title = title, subtitle = subtitle, posterUrl = posterUrl),
        startOffset = startOffset.toDouble(),
    )
    return CastLoad(
        contentUrl = streamUrl,
        contentType = if (progressiveUrl != null) "video/mp2t" else castContentType(method),
        payloadJson = castJson.encodeToString(payload),
        startPositionSec = (positionSec - startOffset).coerceAtLeast(0),
        title = title,
        subtitle = subtitle,
        imageUrl = posterUrl?.let { if (it.startsWith(api.apiUrl)) withPlaybackToken(it, token) else it },
    )
}

/**
 * Move playback between this device and a cast receiver.
 *
 * A cast session is not a second player, it is the same watch continued somewhere else:
 * the local stream is paused where it stood, the receiver is handed that position, and
 * the transport on screen becomes the mini controller. Handing back reverses it, at
 * wherever the receiver had got to — so ending a cast never costs the viewer their place.
 *
 * Progress is the receiver's to report while it plays, when it can: the Kobbler receiver
 * saves directly against the server every few seconds, and a second writer with a staler
 * position would undo those. A receiver without [CastFeature.ReceiverReportsProgress] is
 * saved for from here, off the positions it reports.
 */
@Composable
fun CastHandoff(
    cast: CastSender,
    gps: GlobalPlayerState,
    api: KobblerApi,
    player: Player?,
    onResumeHere: (mediaType: String, mediaId: String) -> Unit = { _, _ -> },
) {
    LaunchedEffect(cast, api) {
        // The receiver app id arrives with the server config, and there is nothing for
        // the sender to attach to without one. The probe behind it is memoised, so this
        // is the same one the library screens do rather than a request of its own.
        runCatching { api.checkStreamingAvailability() }
        cast.start()
    }

    val device by cast.device.collectAsState()
    LaunchedEffect(cast) { cast.volume.collect { gps.castVolume = it } }
    // What the receiver is playing, which is not always what this device last loaded:
    // picking the next episode here has to move the cast too, not start a second watch.
    var castedMediaId by remember { mutableStateOf<String?>(null) }
    var receiverDecodes by remember { mutableStateOf<ClientCapabilities?>(null) }

    LaunchedEffect(device?.name, device?.connecting) {
        receiverDecodes = null
        if (device?.connecting == false) cast.send("CAPABILITIES_REQUEST", "")
    }

    LaunchedEffect(device, gps.mediaId) {
        val target = device
        if (target == null) {
            castedMediaId = null
            handBackFromCast(gps, api, player, onResumeHere)
            return@LaunchedEffect
        }
        if (player == null) return@LaunchedEffect
        val mediaId = gps.mediaId
        if (mediaId == null) {
            // Joined a cast that was already running — the app reopened mid-watch.
            if (!target.connecting && gps.castSession == null) cast.send("STATUS_REQUEST", "")
            return@LaunchedEffect
        }
        if (mediaId == castedMediaId) return@LaunchedEffect
        if (gps.mediaType !in CastableTypes) return@LaunchedEffect
        // A title picked while casting never starts here, so the player's clock is still
        // the last title's; the session it was opened with is the only account of it.
        val switching = castedMediaId != null
        val positionMs = gps.castSession?.takeIf { it.connecting }?.positionMs
            ?: gps.timeline.toAbsoluteMs(if (switching) gps.pendingSeekMs else player.currentMs.value)
        val durationMs = if (switching) ((gps.streamSession?.durationSeconds ?: 0.0) * 1000).toLong()
        else gps.timeline.absoluteDurationMs(player.durationMs.value)
        // Carried on the held session so a cast that never starts hands back what was here.
        val wasPlaying = gps.castSession?.takeIf { it.connecting }?.isPlaying ?: player.isPlaying.value
        // Stopped here the moment a receiver is picked: opening the session takes seconds,
        // and the viewer has already chosen where they are watching.
        player.pause()
        if (gps.isFullscreen) {
            gps.isFullscreen = false
            gps.isMiniPlayer = true
        }
        val held = CastSessionDto(
            deviceName = target.name,
            mediaId = mediaId,
            mediaType = gps.mediaType,
            mediaTitle = gps.title,
            subtitle = gps.subtitle,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = wasPlaying,
            connecting = true,
        )
        // Ending the session is what hands the watch back, so it needs a session to hand back from.
        suspend fun keepHere(notice: String) {
            if (gps.castSession == null) gps.castSession = held
            gps.castNotice.show(notice)
            gps.castComesBack = true
            cast.stop()
        }
        if (target.connecting) {
            gps.castSession = held
            // Nothing has moved yet, so calling it off leaves the viewer where they were.
            gps.onCastDisconnect = {
                gps.castComesBack = true
                gps.teardownScope.launch { cast.stop() }
            }
            gps.onCastPlayHere = gps.onCastDisconnect
            return@LaunchedEffect
        }
        // Nothing the server makes carries a film's sound alone, and a speaker plays no picture.
        if (target.audioOnly) {
            keepHere("${target.name} can't play video")
            return@LaunchedEffect
        }
        // A receiver from before it could say answers nothing, and is judged by its name.
        val decodes = withTimeoutOrNull(CapabilitiesWait) { snapshotFlow { receiverDecodes }.filterNotNull().first() }
            ?: castCapabilities(target.name)
        val load = gps.castLoad(
            api = api,
            capabilities = decodes,
            positionSec = (positionMs / 1000).toInt(),
            durationSec = durationMs / 1000.0,
            playsHls = CastFeature.Hls in cast.features,
        )
        if (load == null) {
            keepHere(couldNotPlay(target.name))
            return@LaunchedEffect
        }

        cast.load(load)
        gps.castSession = CastSessionDto(
            deviceName = target.name,
            mediaId = mediaId,
            mediaType = gps.mediaType,
            mediaTitle = gps.title,
            subtitle = gps.subtitle,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = true,
        )
        armCastTransport(cast, gps)
        castedMediaId = mediaId
        cast.send("TRACKS_REQUEST", "")
    }

    LaunchedEffect(cast) {
        var savedForReceiver: TimeMark? = null
        cast.events.collect { event ->
            when (event) {
                is CastEvent.NowPlaying -> if (gps.castSession == null && gps.mediaId == null) {
                    val name = cast.device.value?.name ?: return@collect
                    gps.castSession = CastSessionDto(
                        deviceName = name,
                        mediaId = event.mediaId,
                        mediaType = event.mediaType,
                        mediaTitle = event.title,
                        subtitle = event.subtitle,
                        positionMs = (event.positionSec * 1000).toLong(),
                        durationMs = (event.durationSec * 1000).toLong(),
                        isPlaying = event.isPlaying,
                    )
                    gps.posterUrl = event.posterUrl
                    armCastTransport(cast, gps)
                    castedMediaId = event.mediaId
                    cast.send("TRACKS_REQUEST", "")
                }
                is CastEvent.Position -> if (!castScrubIsSettling(gps)) {
                    gps.castSession = gps.castSession?.copy(
                        positionMs = (event.positionSec * 1000).toLong(),
                        durationMs = (event.durationSec * 1000).toLong()
                            .takeIf { it > 0 } ?: gps.castSession?.durationMs ?: 0L,
                        isPlaying = event.isPlaying,
                    )
                    val due = !event.isPlaying || savedForReceiver?.let { it.elapsedNow() >= SenderSaveEvery } != false
                    if (CastFeature.ReceiverReportsProgress !in cast.features && due) {
                        savedForReceiver = TimeSource.Monotonic.markNow()
                        saveForReceiver(gps, api)
                    }
                }
                // The receiver reached the end of what it had and found nothing to
                // follow it. Nothing to hand back to, so the session just closes.
                CastEvent.Finished -> {
                    if (player != null && gps.isActive) gps.stop(player, api, gps.teardownScope)
                    else dropCast(gps)
                    cast.stop()
                }
                // A receiver that has been playing for a day outlives the credential it
                // was handed, and it asks rather than stopping.
                CastEvent.Expired -> api.castToken()?.let { token ->
                    cast.send("TOKEN_REFRESH", """{"token":"$token"}""")
                }
                is CastEvent.EpisodeChanged -> gps.castSession = gps.castSession?.copy(
                    mediaId = event.episodeId,
                    mediaType = "episode",
                    mediaTitle = event.showTitle.ifBlank { gps.castSession?.mediaTitle.orEmpty() },
                    subtitle = event.label,
                    positionMs = 0,
                    tracks = null,
                    skip = null,
                )
                is CastEvent.Capabilities -> receiverDecodes = event.capabilities
                is CastEvent.TracksChanged -> gps.castSession = gps.castSession?.copy(tracks = event.tracks)
                is CastEvent.SkipChanged -> gps.castSession = gps.castSession?.copy(skip = event.skip)
                CastEvent.Failed -> gps.castSession?.takeUnless { it.connecting }?.let { session ->
                    gps.castNotice.show(couldNotPlay(session.deviceName))
                    gps.castComesBack = true
                    cast.stop()
                }
                // A cast book and a read-aloud are their own screens' to follow.
                is CastEvent.AudiobookFileChanged, CastEvent.TtsFinished, is CastEvent.Refused -> Unit
            }
        }
    }
}

/**
 * How long a scrub owns the transport before the receiver's own account of it is believed.
 *
 * The receiver broadcasts every five seconds, so one that was already in flight when the
 * viewer let go carries the position they scrubbed away from. Believing it drags the bar
 * back for the rest of that interval, which reads as the scrub having been ignored — the
 * seek itself landed.
 */
private val CastScrubSettle = 4.seconds
private const val CastVolumeSettle = 120L

private val CapabilitiesWait = 2.seconds

private fun couldNotPlay(deviceName: String) = "$deviceName couldn't play this"

/** How often this device saves for a receiver that cannot save for itself; a pause saves at once. */
private val SenderSaveEvery = 5.seconds

private suspend fun saveForReceiver(gps: GlobalPlayerState, api: KobblerApi) {
    val session = gps.castSession ?: return
    val type = session.mediaType ?: return
    val id = session.mediaId ?: return
    if (session.positionMs > 0) gps.reportProgress(api, type, id, session.positionMs)
}

/**
 * Move the receiver, and show it as moved.
 *
 * The playhead is put where the viewer left it rather than where the receiver last said
 * it was: the seek is a round trip across the house, and the bar has to answer to the
 * hand on it now.
 */
private fun castSeek(cast: CastSender, gps: GlobalPlayerState, absoluteMs: Long) {
    val at = absoluteMs.coerceAtLeast(0L)
    gps.castSession = gps.castSession?.copy(positionMs = at)
    gps.castScrubbedAt = TimeSource.Monotonic.markNow()
    gps.teardownScope.launch { cast.seekTo((at / 1000).toInt()) }
}

private fun armCastTransport(cast: CastSender, gps: GlobalPlayerState) {
    gps.onCastPlayPause = {
        gps.castSession = gps.castSession?.let { it.copy(isPlaying = !it.isPlaying) }
        gps.teardownScope.launch { cast.togglePlayPause() }
    }
    gps.onCastDisconnect = { gps.teardownScope.launch { cast.stop() } }
    gps.onCastPlayHere = {
        gps.castComesBack = true
        gps.teardownScope.launch { cast.stop() }
    }
    var volumeSend: Job? = null
    gps.onCastVolume = { level ->
        gps.castVolume = level
        // A dragged slider asks for a new level every frame, and each is a request to the receiver.
        volumeSend?.cancel()
        volumeSend = gps.teardownScope.launch {
            delay(CastVolumeSettle)
            cast.setVolume(level)
        }
    }
    gps.onCastSeek = { absoluteMs -> castSeek(cast, gps, absoluteMs) }
    gps.onCastSubtitle = { id ->
        gps.castSession = gps.castSession?.let { it.copy(tracks = it.tracks?.copy(activeSubtitleId = id)) }
        gps.teardownScope.launch { cast.send("SUBTITLE_CHANGE", "{\"trackId\":${id ?: "null"}}") }
    }
    gps.onCastAudio = { streamIndex ->
        gps.castSession = gps.castSession?.let { it.copy(tracks = it.tracks?.copy(activeAudioIndex = streamIndex)) }
        gps.teardownScope.launch { cast.send("AUDIO_SWITCH", "{\"streamIndex\":$streamIndex}") }
    }
}

private fun dropCast(gps: GlobalPlayerState) {
    gps.castSession = null
    gps.isCastExpanded = false
    gps.onCastPlayPause = null
    gps.onCastDisconnect = null
    gps.onCastPlayHere = null
    gps.onCastVolume = null
    gps.castComesBack = false
    gps.onCastSeek = null
    gps.onCastSubtitle = null
    gps.onCastAudio = null
    gps.castScrubbedAt = null
}

private fun castScrubIsSettling(gps: GlobalPlayerState): Boolean =
    gps.castScrubbedAt?.elapsedNow()?.let { it < CastScrubSettle } == true

/**
 * What is left once the receiver is let go: nothing but the place it had got to, unless the watch
 * was asked back here, by the viewer or by a receiver that could not play it.
 *
 * The local player was only paused, so its stream is still open — but it is paused at
 * where the handover happened, which by now is however long the cast ran ago.
 */
private suspend fun handBackFromCast(
    gps: GlobalPlayerState,
    api: KobblerApi,
    player: Player?,
    onResumeHere: (mediaType: String, mediaId: String) -> Unit,
) {
    val cast = gps.castSession ?: return
    // One that never connected took nothing away from here.
    val comesBack = gps.castComesBack || cast.connecting
    dropCast(gps)
    if (!comesBack) {
        // The receiver's last word is saved after the player is gone, whose own place is where the cast began.
        if (player != null && gps.isActive) gps.stop(player, api, gps.teardownScope)
        val type = cast.mediaType
        val id = cast.mediaId
        if (type != null && id != null && cast.positionMs > 0) gps.teardownScope.launch { gps.reportProgress(api, type, id, cast.positionMs) }
        return
    }
    // What the receiver was playing is not open here: it went on to another episode, or
    // this device joined a cast already running. It is opened the way any title is.
    if (cast.mediaId != gps.mediaId) {
        if (player != null && gps.isActive) gps.stop(player, api, gps.teardownScope)
        val type = cast.mediaType ?: return
        val id = cast.mediaId ?: return
        // The stop just now restarts the effect running this, so the rest is handed to a scope that outlives it.
        gps.teardownScope.launch {
            if (cast.positionMs > 0) gps.reportProgress(api, type, id, cast.positionMs)
            onResumeHere(type, id)
        }
        return
    }
    gps.isMiniPlayer = false
    gps.isFullscreen = true
    if (player != null) {
        val resume = gps.isVideoPlaying && cast.isPlaying
        if (cast.positionMs > 0) player.landAt(gps.timeline.toPlayerMs(cast.positionMs), resume = resume)
        else if (resume) player.play()
    }
    val mediaType = gps.mediaType
    val mediaId = gps.mediaId
    if (mediaType != null && mediaId != null && cast.positionMs > 0) {
        gps.reportProgress(api, mediaType, mediaId, cast.positionMs)
    }
}
