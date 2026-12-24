package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.livetv.settled
import dev.kobbler.kobplayer.Player
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay

/** The channels a live player can move between, in the guide's order, which never changes. */
@Immutable
internal class ChannelColumn(val channels: List<PlayerChannel>) {
    private val byNumber = channels.filter { it.number != null }.sortedBy { it.numberKey }

    /** The channel [step] rows on from the one with [id]; the list goes round. */
    fun beside(id: String?, step: Int): PlayerChannel? = channels.stepFrom(id, step)

    /** What the remote's own Channel buttons mean: the next number, not the next row. */
    fun nextNumber(id: String?, step: Int): PlayerChannel? =
        if (byNumber.any { it.id == id }) byNumber.stepFrom(id, step) else beside(id, step)

    fun numbered(digits: String): PlayerChannel? = channels.firstOrNull { it.number == digits }

    private fun List<PlayerChannel>.stepFrom(id: String?, step: Int): PlayerChannel? {
        if (isEmpty()) return null
        return this[(indexOfFirst { it.id == id }.coerceAtLeast(0) + step).mod(size)]
    }
}

private val PlayerChannel.numberKey: Double get() = number?.replace('-', '.')?.toDoubleOrNull() ?: Double.MAX_VALUE

private const val MaxChannels = 400
private val ColumnAhead = 6.hours
private val ColumnRefresh = 5.minutes

/** Null while it is still being fetched for the first time. */
@Composable
internal fun rememberChannelColumn(api: KobblerApi, iptv: Boolean): ChannelColumn? {
    val (state, refresh) = rememberCached(if (iptv) "iptv-rail" else "livetv-rail") {
        if (iptv) api.getIptvFavouriteSchedules(Clock.System.now() + ColumnAhead).map { it.channel.forPlayer(it.programmes) }
        else api.getLiveGuideNow(limit = MaxChannels).map { it.forPlayer() }
    }
    LaunchedEffect(iptv) {
        while (true) {
            delay(ColumnRefresh)
            refresh()
        }
    }
    val channels = state.settled() ?: return null
    return remember(channels) { ChannelColumn(channels) }
}

internal suspend fun switchChannel(to: PlayerChannel, player: Player, state: GlobalPlayerState, api: KobblerApi) {
    if (to.iptv != null) switchIptvChannel(to.iptv, player, state, api)
    else if (to.tuner != null) switchLiveChannel(to.tuner, player, state, api)
}
