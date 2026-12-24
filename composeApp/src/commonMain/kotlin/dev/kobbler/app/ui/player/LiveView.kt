package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.NoListings
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.dashboard.livetv.timeUntil
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.ui.BarRange
import dev.kobbler.kobplayer.ui.LiveStanding
import dev.kobbler.kobplayer.ui.PlayerHeading
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A live picture as the controls draw it: its bar in clock times, its title, and where it stands. */
@Immutable
internal class LiveView(
    val title: String,
    val subtitle: String?,
    val heading: PlayerHeading,
    val aside: String?,
    val notice: String?,
    val range: BarRange,
    val standing: LiveStanding,
    val position: StateFlow<Long>,
    val durationMs: Long,
    val seek: (Long) -> Unit,
    /** The bar's far end is the live edge, so there is nothing further along it to go to. */
    val endsLive: Boolean,
    val cell: GuideCell?,
    /** Goes to the start of the programme on now; null when that was before the tune and nobody kept it. */
    val startOver: (() -> Unit)?,
)

private const val EdgeStepMs = 5_000L

@Composable
internal fun rememberLiveView(
    state: GlobalPlayerState,
    player: Player,
    api: KobblerApi,
    position: StateFlow<Long>,
    durationMs: Long,
    seekTo: (Long) -> Unit,
): LiveView {
    val scope = rememberCoroutineScope()
    val wall = rememberGuideClock(active = true)
    val live = state.live
    val buffer = state.liveBuffer
    val bufferMs = ((buffer?.liveEdgeSeconds ?: 0.0) * 1000).toLong()
    val rewindable = state.mediaType == "livetv" && state.livePlaylistUrl != null
    // The raw stream has no timeline of its own, so until a rewind the bar is drawn over the
    // server's buffer with the playhead pinned to its end. Keyed on the playlist, which the tune
    // reports, and not on the buffer, which a poll reports ten seconds later.
    val pinned = !state.liveTimeshift
    val edgeMs = if (pinned) bufferMs else durationMs / EdgeStepMs * EdgeStepMs
    val clock = remember(edgeMs, pinned, buffer?.retainedSeconds, live.channel?.id, wall.now) {
        LiveClock(edgeMs, ((buffer?.retainedSeconds ?: 0.0) * 1000).toLong(), Clock.System.now())
    }
    val shownPosition: StateFlow<Long> = remember(pinned, bufferMs, position) { if (pinned) MutableStateFlow(bufferMs) else position }
    val schedule = live.schedule
    val cell by shownPosition.collectAsPlayheadState(schedule, clock) { ms -> schedule.cellAt(clock.timeAt(ms)) }
    val show by shownPosition.collectAsPlayheadState(schedule, clock) { ms -> clock.timeAt(ms).let { at -> schedule.cellAt(at)?.showAt(at) } }
    val behind by shownPosition.collectAsPlayheadState(durationMs, pinned) { ms -> if (pinned) null else behindLabel((durationMs - ms) / 1000) }
    val watchedFrom by shownPosition.collectAsPlayheadState(clock) { ms -> clock.timeAt(ms).localHhMm() }

    val watching = cell?.start ?: clock.at
    val tunedAt = live.tunedAt ?: clock.at
    val range = remember(schedule, clock, watching, tunedAt, rewindable) { liveBar(schedule, clock, watching, tunedAt, rewindable) }
    val ended = cell?.let { it.end <= clock.at } == true
    val next = schedule.firstOrNull { it.start >= (cell?.end ?: clock.at) }
    val recording = live.channel?.id?.let { live.recordings[it] } != null || cell?.shows?.any { it.recording && it.recordingId !in live.stopped } == true
    val archived = show?.takeIf { state.mediaType == "iptv" && live.archived && api.canWant }

    val name = live.channel?.name ?: state.title
    val listed = show?.title ?: cell?.title ?: state.subtitle?.takeIf { it.isNotBlank() }

    return LiveView(
        title = listed ?: name,
        subtitle = show?.episode,
        heading = PlayerHeading(
            logoUrl = if (listed != null) live.channel?.logoUrl ?: state.posterUrl.takeIf { state.mediaType == "livetv" } else null,
            name = name.takeIf { listed != null },
            note = when {
                behind != null -> "Watching from $watchedFrom"
                listed == null -> NoListings
                else -> cell?.let { "${timeUntil(it.end, clock.at)} left" }
            },
            recording = if (!recording) null else cell?.let { "Recording until ${it.end.localHhMm()}" } ?: "Recording",
        ),
        aside = next?.let { "Next ${it.start.localHhMm()} ${it.title}" },
        notice = if (buffer?.preempted == true) "A recording is using this tuner. You can watch what is saved; live comes back when a tuner is free." else null,
        range = range,
        standing = LiveStanding(behind, onGoLive = { seekTo(liveEdgeSeekMs(durationMs)) }, edgeTaken = buffer?.preempted == true),
        position = shownPosition,
        durationMs = if (pinned) bufferMs else durationMs,
        seek = when {
            !rewindable -> { _ -> }
            pinned -> { ms -> val at = timeshiftTargetSeconds(ms, bufferMs)
                if (at != null) scope.launch { enterLiveTimeshift(state, player, api, seekToSec = at) }
            }
            else -> seekTo
        },
        endsLive = !ended,
        cell = cell,
        startOver = if (archived != null) ({ startOverIptv(archived, player, state, api) }) else show?.start?.takeIf { rewindable && it > tunedAt && clock.msAt(it) >= clock.savedFromMs }?.let { start ->
            {
                val at = (clock.msAt(start) / 1000).toInt()
                if (pinned) scope.launch { enterLiveTimeshift(state, player, api, seekToSec = at) } else seekTo(at * 1000L)
            }
        },
    )
}

private fun List<GuideCell>.cellAt(time: Instant): GuideCell? = firstOrNull { it.isOn(time) }
