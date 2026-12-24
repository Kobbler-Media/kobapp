package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Recording from the player. It belongs to the channel: changing channel leaves it running, coming back finds it. */
@Immutable
internal class RecordControl(val recording: Boolean, val enabled: Boolean, val toggle: () -> Unit)

/** How a source records: null [begin] when it has nothing to record yet. [stop] says whether anything was kept. */
private class Recorder(val begin: (suspend () -> String)?, val stop: suspend (String) -> Boolean)

@Composable
internal fun rememberRecordControl(state: GlobalPlayerState, api: KobblerApi): RecordControl? {
    val live = state.live
    val channelId = live.channel?.id
    val show = live.schedule.firstOrNull { it.isOn(nowInstant()) }?.showAt(nowInstant())
    val recorder = when (state.mediaType) {
        "livetv" -> Recorder(
            begin = state.liveSessionId?.let { sid -> { api.recordLiveSession(sid, state.liveNowGuideId).id } },
            stop = { api.stopLiveRecording(it); true },
        )
        "iptv" -> if (!api.canWant) return null else Recorder(
            begin = show?.let { { api.recordIptvProgramme(it.id).id } },
            stop = { api.stopIptvRecording(it).status != "cancelled" },
        )
        else -> return null
    }
    val listed = show?.takeIf { it.recording }?.recordingId?.takeIf { it !in live.stopped }
    val recordingId = channelId?.let { live.recordings[it] } ?: listed
    var asking by remember(channelId) { mutableStateOf(false) }
    return RecordControl(recording = recordingId != null || asking, enabled = channelId != null && !asking && (recordingId != null || recorder.begin != null)) {
        if (channelId == null) return@RecordControl
        asking = recordingId == null
        state.teardownScope.launch {
            try {
                if (recordingId == null) {
                    recorder.begin?.invoke()?.let { live.recordings[channelId] = it }
                } else {
                    live.recordings.remove(channelId)
                    live.stopped += recordingId
                    state.flashNote(if (recorder.stop(recordingId)) "Recording stopped" else "Recording cancelled before it began")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (recordingId != null) {
                    live.stopped -= recordingId
                    live.recordings[channelId] = recordingId
                }
                state.flashNote(if (recordingId == null) "That couldn't be recorded" else "That couldn't be stopped")
            } finally {
                asking = false
            }
        }
    }
}

private const val IptvRecordingsEveryMs = 30_000L

/** The antenna's buffer says when its channel is being recorded; for a provider's channel only the list does. */
@Composable
internal fun IptvRecordingPoll(state: GlobalPlayerState, api: KobblerApi) {
    val channelId = state.live.channel?.id ?: return
    LaunchedEffect(channelId) {
        while (true) {
            val shown = state.live.recordings[channelId]
            val running = try {
                api.getRunningIptvRecordings()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (running != null) state.live.recordingHeard(channelId, shown, running.firstOrNull { it.channelId == channelId }?.id)
            delay(IptvRecordingsEveryMs)
        }
    }
}
