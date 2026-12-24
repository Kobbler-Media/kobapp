package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.TrackInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** What can be heard and read here, and what is chosen, whether the file or the server carries it. */
@Immutable
internal class PlayerTracks(
    val audio: List<TrackInfo>,
    val selectedAudio: TrackInfo?,
    val selectAudio: (TrackInfo?) -> Unit,
    val subtitles: List<TrackInfo>,
    val selectedSubtitle: TrackInfo?,
    val selectSubtitle: (TrackInfo?) -> Unit,
)

@Composable
internal fun rememberPlayerTracks(state: GlobalPlayerState, player: Player, api: KobblerApi): PlayerTracks {
    val scope = rememberCoroutineScope()
    val vlcAudioTracks by player.audioTracks.collectAsState()
    val vlcSelectedAudioTrack by player.selectedAudioTrack.collectAsState()
    val vlcSubtitleTracks by player.subtitleTracks.collectAsState()
    val vlcSelectedSubtitleTrack by player.selectedSubtitleTrack.collectAsState()

    val titleKey = state.playbackTitleKey
    val useServerAudio = state.serverAudioTracks.size > 1
    val audioTracks: List<TrackInfo> = if (useServerAudio) {
        state.serverAudioTracks.audioTrackInfos()
    } else vlcAudioTracks.audioLabelledBy(state.serverAudioTracks)
    val selectedAudioTrack: TrackInfo? = if (useServerAudio) {
        state.selectedServerAudioIndex?.let { idx -> audioTracks.find { it.id == idx.toString() } }
    } else vlcSelectedAudioTrack?.let { selected -> audioTracks.firstOrNull { it.id == selected.id } ?: selected }
    val isDirectPlayAudio = useServerAudio
        && vlcAudioTracks.size == state.serverAudioTracks.size
        && vlcAudioTracks.isNotEmpty()
    val onSelectAudioTrack: (TrackInfo?) -> Unit = { track ->
        if (useServerAudio && track != null) {
            rememberAudioChoice(titleKey, state.serverAudioTracks.firstOrNull { it.streamIndex.toString() == track.id }?.title)
        }
        when {
            isDirectPlayAudio && track != null -> {
                val streamIdx = track.id.toIntOrNull()
                if (streamIdx != null && streamIdx != state.selectedServerAudioIndex) {
                    val nth = state.serverAudioTracks.indexOfFirst { it.streamIndex == streamIdx }
                    val targetVlc = vlcAudioTracks.getOrNull(nth)
                    if (targetVlc != null) {
                        player.selectAudioTrack(targetVlc)
                        state.selectedServerAudioIndex = streamIdx
                    }
                }
            }
            useServerAudio -> {
                val sid = state.sessionId
                val streamIdx = track?.id?.toIntOrNull()
                if (sid != null && streamIdx != null && streamIdx != state.selectedServerAudioIndex) {
                    scope.launch {
                        switchAudioAndResume(api, player, state, sid, streamIdx)
                    }
                }
            }
            else -> player.selectAudioTrack(track)
        }
    }

    // A debrid stream opens with subtitles off: whether a track is forced, or what language
    // it is in, is only known once the server has read the tracks' text, which is after the
    // player has opened. The server decides this for a library file at open time; this is
    // the same rule, late.
    var viewerPickedSubtitles by remember(state.sessionId) { mutableStateOf(false) }
    val playingAudio = state.serverAudioTracks.firstOrNull { it.streamIndex == state.selectedServerAudioIndex }
    LaunchedEffect(state.sessionId, state.serverSubtitleTracks, playingAudio) {
        val server = state.serverSubtitleTracks
        if (!state.isDebrid || state.renderableServerSubtitles.isNotEmpty() || server.isEmpty()) return@LaunchedEffect
        val prefs = dev.kobbler.app.data.TrackPrefs.current()
        val foreignAudio = prefs.subtitlesEnabled && playingAudio?.isForeignTo(prefs.audioLanguage) == true
        val languages = listOfNotNull(prefs.subtitleLanguage, prefs.audioLanguage).distinct()
        if (!foreignAudio && server.none { it.isForced }) return@LaunchedEffect
        val wanted = player.subtitleTracks.mapNotNull { it.unaskedBy(server, foreignAudio, languages, playingAudio?.language) }.first()
        if (!viewerPickedSubtitles && player.selectedSubtitleTrack.value == null) player.selectSubtitleTrack(wanted)
    }

    val renderableServerSubs = state.renderableServerSubtitles
    val useServerSubs = renderableServerSubs.isNotEmpty()
    val subtitleTracks: List<TrackInfo> = if (useServerSubs) {
        renderableServerSubs.subtitleTrackInfos()
    } else vlcSubtitleTracks.labelledBy(state.serverSubtitleTracks)
    val selectedSubtitleTrack: TrackInfo? = if (useServerSubs) {
        state.selectedServerSubtitleTrackId?.let { id -> subtitleTracks.firstOrNull { it.id == id } }
    } else vlcSelectedSubtitleTrack?.let { selected -> subtitleTracks.firstOrNull { it.id == selected.id } ?: selected }
    val onSelectSubtitleTrack: (TrackInfo?) -> Unit = { track ->
        viewerPickedSubtitles = true
        if (useServerSubs) {
            player.selectSubtitleTrack(null)
            state.selectedServerSubtitleTrackId = track?.id
        } else {
            player.selectSubtitleTrack(track)
        }
    }

    return PlayerTracks(audioTracks, selectedAudioTrack, onSelectAudioTrack, subtitleTracks, selectedSubtitleTrack, onSelectSubtitleTrack)
}

/**
 * Restart the session on another audio track and put the playhead back where it was.
 *
 * The server honours `resume_time` by rebasing the playlist, so the position that goes
 * out is absolute and the one that comes back has to be read against the new timeline.
 */
internal suspend fun switchAudioAndResume(
    api: KobblerApi,
    player: Player,
    state: GlobalPlayerState,
    sessionId: String,
    audioStreamIndex: Int,
) {
    val posMs = state.timeline.toAbsoluteMs(player.currentMs.value)
    val newSession = api.switchAudioTrack(
        sessionId, audioStreamIndex, (posMs / 1000).toInt(), state.fileId,
    ) ?: return
    state.selectedServerAudioIndex = audioStreamIndex
    state.serverAudioTracks = newSession.audioTracks
    state.trackLoudness += newSession.audioTracks.loudnessByStream()
    state.sessionId = newSession.sessionId
    state.timeline = PlayerTimeline.of(newSession.serverStartSeconds)
    val seekMs = state.timeline.toPlayerMs(posMs)
    state.openStream(
        player,
        dev.kobbler.kobplayer.MediaSource.Url(
            api.playerUrl(newSession.url),
            networkCacheMs = api.networkCacheMsFor(newSession.url),
            startTimeSec = (seekMs / 1000).toInt().takeIf { it > 0 },
            durationHintMs = durationHintMs(newSession, state.timeline),
            reopenAt = transcodeReopen(api, newSession, state.timeline),
            disc = newSession.discPlaylist?.let(DiscStart::Title),
        ),
    )
    // Through the player's own resume path, so the switch is checked and repaired like
    // any other start rather than silently dropping the viewer at the top of the episode.
    state.pendingSeekMs = seekMs
    state.playUnmuted(player)
}
