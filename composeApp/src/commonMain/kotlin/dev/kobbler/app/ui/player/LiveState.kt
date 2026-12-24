package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvEpgEntry
import dev.kobbler.app.data.IptvStreamDto
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveLeases
import dev.kobbler.app.ui.dashboard.iptv.iptvName
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.app.ui.dashboard.livetv.toRow
import dev.kobbler.app.ui.dashboard.livetv.toShow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.mapNotNull

/** A channel as the player knows it, from the aerial or from a provider. */
@Immutable
class PlayerChannel internal constructor(
    val id: String,
    val name: String,
    val number: String?,
    val logoUrl: String?,
    internal val cells: List<GuideCell>,
    internal val tuner: LiveChannel? = null,
    internal val iptv: IptvChannel? = null,
) {
    internal fun cellAt(now: Instant): GuideCell? = cells.firstOrNull { it.isOn(now) }
    internal fun nextAfter(cell: GuideCell): GuideCell? = cells.firstOrNull { it.start >= cell.end }
    internal fun titleAt(now: Instant): String? = cellAt(now)?.let { it.showAt(now)?.title ?: it.title }
}

internal fun LiveChannel.forPlayer(cells: List<GuideCell> = guideCells(listOfNotNull(now?.toShow(), next?.toShow()))) =
    PlayerChannel(id, name, lcn, logoUrl, cells, tuner = this)

/** By name alone, as on the IPTV page: providers' icons are whatever they found, often dark on clear. */
internal fun IptvChannel.forPlayer(programmes: List<IptvEpgEntry> = listOfNotNull(nowPlaying)) =
    PlayerChannel(id, iptvName(name), null, null, guideCells(programmes.mapNotNull { it.toShow() }), iptv = this)

/** What a live channel adds to a player: where it came from, what is on it, and the one being changed to. */
@Stable
class LiveState internal constructor() {
    var channel by mutableStateOf<PlayerChannel?>(null)
        internal set
    /** What was on before this, for the way back. */
    var previous by mutableStateOf<PlayerChannel?>(null)
        internal set
    /** Asked for and not up yet; the picture is still the one before. */
    var changingTo by mutableStateOf<PlayerChannel?>(null)
        internal set
    /** Tuned from another channel, and its picture is not up yet. */
    internal var arriving by mutableStateOf(false)
    /** Goes up by one each time a channel change lands, so the title can be shown for a moment. */
    var arrivals by mutableIntStateOf(0)
        internal set
    var tunedAt by mutableStateOf<Instant?>(null)
        internal set
    /** The provider's stream that is on, and how many carry this channel. */
    var stream by mutableStateOf<IptvStreamDto?>(null)
        internal set
    var streamCount by mutableIntStateOf(0)
        internal set
    /** The provider keeps this channel's programmes, so the one on now can be started over. */
    var archived by mutableStateOf(false)
        internal set
    internal var catchup: CatchupTry? = null
    /** Every tuner is taken, and by what. */
    var busy by mutableStateOf<LiveLeases?>(null)
        internal set
    /** Recordings running, by channel, whoever began them: a channel change leaves them running. */
    internal val recordings = mutableStateMapOf<String, String>()
    /** Over, though a listing fetched before that still says they are recording. */
    internal val stopped = mutableStateListOf<String>()
    /** Seen running by the server: one asked for here may take a moment to begin. */
    private val begun = mutableSetOf<String>()
    internal var schedule by mutableStateOf<List<GuideCell>>(emptyList())
        private set
    private var scheduleOf: String? = null

    internal fun tuned(to: PlayerChannel, now: Instant = Clock.System.now()) {
        val from = channel
        if (from != null && from.id != to.id) {
            previous = from
            arrivals++
            arriving = true
        }
        channel = to
        changingTo = null
        busy = null
        tunedAt = now
        list(to)
    }

    private fun list(of: PlayerChannel) {
        if (scheduleOf == of.id) return
        scheduleOf = of.id
        schedule = of.cells
    }

    /** What the server says is recording [channelId]. [shown] is what was up when it was asked: an answer older than a press is no answer. */
    internal fun recordingHeard(channelId: String, shown: String?, running: String?) {
        if (recordings[channelId] != shown || running in stopped) return
        if (running != null) {
            begun += running
            recordings[channelId] = running
        } else if (shown in begun) {
            recordings.remove(channelId)?.let { stopped += it }
        }
    }

    /** A first tune that may never land still says which channel it was and what else carries it. */
    internal fun opening(to: PlayerChannel, streams: Int) {
        if (channel == null) {
            channel = to
            list(to)
        }
        streamCount = streams
    }

    internal fun scheduled(id: String, cells: List<GuideCell>) {
        if (scheduleOf == id && cells.isNotEmpty()) schedule = cells
    }

    internal fun ended() {
        channel = null
        stream = null
        streamCount = 0
        archived = false
        catchup = null
        arriving = false
        changingTo = null
        busy = null
        tunedAt = null
        schedule = emptyList()
        scheduleOf = null
    }
}

/** The channel being changed to, until its picture is up. */
internal val GlobalPlayerState.channelComing: PlayerChannel?
    get() = live.changingTo ?: live.channel?.takeIf { live.arriving && isStarting }

private val ScheduleBehind = 2.hours
private val ScheduleAhead = 8.hours
private val ScheduleEvery = 30.minutes

/** Keeps the day around the playhead for the channel that is on: the bar, its ticks and "Next" are read from it. */
@Composable
internal fun LiveScheduleFeed(state: GlobalPlayerState, api: KobblerApi) {
    val channel = state.live.channel ?: return
    LaunchedEffect(channel.id) {
        while (true) {
            val now = Clock.System.now()
            val cells = try {
                if (channel.iptv != null) guideCells(api.getIptvChannelEpg(channel.id).mapNotNull { it.toShow() })
                else api.getLiveGuide((now - ScheduleBehind).toString(), (now + ScheduleAhead).toString(), listOf(channel.id)).firstOrNull()?.toRow()?.cells.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            state.live.scheduled(channel.id, cells)
            delay(ScheduleEvery)
        }
    }
}
