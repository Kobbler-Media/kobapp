package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveWatch
import dev.kobbler.kobplayer.Player
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.launch

// Under this a tune is channel surfing rather than watching.
private val ShortestWatch = 5.seconds

/** Adds up the time one programme actually played. */
internal class WatchedTime(private val channelId: String, private val guideId: String?, private val time: TimeSource = TimeSource.Monotonic) {
    private val startedAt = Clock.System.now()
    private var played = Duration.ZERO
    private var since: TimeMark? = null

    fun playing(on: Boolean) {
        since?.let { played += it.elapsedNow() }
        since = if (on) time.markNow() else null
    }

    /** The stretch so far, once. */
    fun take(fromBuffer: Boolean): LiveWatch? {
        playing(false)
        val watched = played
        played = Duration.ZERO
        return if (watched < ShortestWatch) null else LiveWatch(channelId, guideId, startedAt, Clock.System.now(), watched, fromBuffer)
    }
}

@Composable
internal fun ReportLiveWatching(gps: GlobalPlayerState, api: KobblerApi, player: Player, time: TimeSource = TimeSource.Monotonic) {
    val channelId = gps.live.channel?.id?.takeIf { gps.mediaType == "livetv" }
    val guideId = gps.liveNowGuideId
    LaunchedEffect(channelId, guideId, player) {
        if (channelId == null) return@LaunchedEffect
        val watched = WatchedTime(channelId, guideId, time)
        gps.watched = watched
        try {
            player.isPlaying.collect(watched::playing)
        } finally {
            watched.take(gps.liveTimeshift)?.let { gps.teardownScope.launch { api.reportLiveWatch(it) } }
        }
    }
}
