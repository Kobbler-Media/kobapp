package dev.kobbler.app.ui.dashboard.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.shows
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.iptv.iptvName
import dev.kobbler.app.ui.dashboard.iptv.toChannel
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.app.ui.dashboard.livetv.guideTimeLabel
import dev.kobbler.app.ui.dashboard.livetv.learnedFavs
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import dev.kobbler.app.ui.dashboard.livetv.parseLiveInstant
import dev.kobbler.app.ui.dashboard.livetv.pickFavs
import dev.kobbler.app.ui.dashboard.livetv.toFav
import dev.kobbler.app.ui.dashboard.livetv.toShow
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Something on a channel, now or soon. [iptv] is null for a channel off the antenna. */
@Immutable
data class LiveCard(
    val key: String,
    val channelId: String,
    val iptv: IptvChannel?,
    val title: String,
    val facts: String,
    val imageUrl: String?,
    val onNow: Boolean,
) {
    internal fun spotlight() = Spotlight(backdropUrl = imageUrl, title = title, facts = facts)
}

private val RefreshEvery = 5.minutes

/**
 * Null until the channels have answered. Asks for nothing when neither kind of live TV is shown,
 * or when films or shows are, which fill Home by themselves.
 */
@Composable
internal fun rememberHomeLive(api: KobblerApi, menu: List<MenuEntry>, active: Boolean): List<HomeRow.Live>? {
    val filled = menu.shows("movies", "tv")
    val antenna = !filled && api.canWant && menu.shows("livetv")
    val iptv = !filled && menu.shows("iptv")
    if (!antenna && !iptv) return emptyList()
    val (state, refresh) = rememberCached("home-live-$antenna-$iptv") { loadHomeLive(api, antenna, iptv) }
    LaunchedEffect(active) {
        while (active) {
            delay(RefreshEvery)
            refresh()
        }
    }
    return when (state) {
        is Async.Ready -> state.value
        is Async.Loading -> null
        is Async.Error -> emptyList()
    }
}

private suspend fun <T> orNull(load: suspend () -> T): T? =
    try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

private suspend fun loadHomeLive(api: KobblerApi, antenna: Boolean, iptv: Boolean): List<HomeRow.Live> = coroutineScope {
    val now = nowInstant()
    val airings = async { orNull { api.getLiveFollowAirings() }.orEmpty() }
    val onNow = async { if (antenna) orNull { api.getLiveOnNow() } else null }
    val channels = async { if (iptv) orNull { api.getIptvFavouriteSchedules(now + 1.hours) }.orEmpty() else emptyList() }
    val (offAir, streamed) = airings.await().partition { it.source == LiveFollowAiring.Tuner }

    listOf(
        HomeRow.Live(
            "live-tv",
            "Live TV for you",
            if (!antenna) emptyList() else pickFavs(offAir.mapNotNull { it.toFav() }, learnedFavs(onNow.await()), now).map {
                it.show.card(it.channelId, it.channelName, null, now)
            },
        ),
        HomeRow.Live(
            "iptv-follows",
            "What you follow on IPTV",
            if (!iptv) emptyList() else streamed.map { it.card(now) },
        ),
        HomeRow.Live(
            "iptv-channels",
            "Your IPTV channels",
            channels.await().map { schedule ->
                val channel = schedule.channel
                val show = schedule.programmes.firstNotNullOfOrNull { p -> p.toShow()?.takeIf { it.isOn(now) } }
                show?.card(channel.id, channel.name, channel, now)
                    ?: LiveCard("c.${channel.id}", channel.id, channel, channel.name, "On now", null, onNow = true)
            },
        ),
    ).filter { it.items.isNotEmpty() }
}

private fun GuideShow.card(channelId: String, channelName: String, iptv: IptvChannel?, now: Instant) = LiveCard(
    key = "$channelId.$id",
    channelId = channelId,
    iptv = iptv,
    title = title,
    facts = facts(start.takeIf { !isOn(now) }, channelName),
    imageUrl = imageUrl,
    onNow = isOn(now),
)

private fun LiveFollowAiring.card(now: Instant): LiveCard {
    val on = live || source == LiveFollowAiring.AlwaysOn
    val source = channels.firstOrNull() ?: IptvSource(channelId, channelName)
    return LiveCard(
        key = key,
        channelId = source.id,
        iptv = source.toChannel(title.takeIf { this.source == LiveFollowAiring.AlwaysOn }),
        title = if (sides.isEmpty()) title else sides.joinToString(" v "),
        facts = facts(parseLiveInstant(startTime)?.takeIf { !on && it > now }, iptvName(source.name)),
        imageUrl = imageUrl,
        onNow = on,
    )
}

private fun facts(startsAt: Instant?, channel: String) = (startsAt?.let(::guideTimeLabel) ?: "On now") + ", $channel"
