package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Recording from the player. It belongs to the channel: changing channel leaves it running, coming back finds it. */
@Immutable
internal class RecordControl(val recording: Boolean, val enabled: Boolean, val toggle: () -> Unit)

@Composable
internal fun rememberRecordControl(state: GlobalPlayerState, api: KobblerApi): RecordControl? {
    if (state.mediaType != "livetv") return null
    val live = state.live
    val channelId = live.channel?.id
    val scope = state.teardownScope
    val scheduled = live.schedule.firstOrNull { it.isOn(nowInstant()) }?.shows?.firstOrNull { it.recording }?.recordingId?.takeIf { it !in live.stopped }
    val recordingId = channelId?.let { live.recordings[it] } ?: scheduled
    var asking by remember(channelId) { mutableStateOf(false) }
    val sid = state.liveSessionId
    return RecordControl(recording = recordingId != null || asking, enabled = sid != null && channelId != null && !asking) {
        if (sid == null || channelId == null) return@RecordControl
        val guideId = state.liveNowGuideId
        asking = recordingId == null
        scope.launch {
            try {
                if (recordingId == null) {
                    live.recordings[channelId] = api.recordLiveSession(sid, guideId).id
                } else {
                    live.recordings.remove(channelId)
                    api.stopLiveRecording(recordingId)
                    live.stopped += recordingId
                    state.flashNote("Recording stopped")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (recordingId != null) live.recordings[channelId] = recordingId
                state.flashNote(if (recordingId == null) "That couldn't be recorded" else "That couldn't be stopped")
            } finally {
                asking = false
            }
        }
    }
}
