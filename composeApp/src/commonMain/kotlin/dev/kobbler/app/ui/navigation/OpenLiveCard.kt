package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.home.LiveCard
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.startIptvWatch
import dev.kobbler.app.ui.player.startLiveWatch
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Plays what is on now; for anything later, or with no player, opens the channel instead. */
internal fun openLiveCard(
    card: LiveCard,
    nav: NavigationState,
    player: Player?,
    gps: GlobalPlayerState,
    api: KobblerApi,
    scope: CoroutineScope,
) {
    val iptv = card.iptv
    val page = if (iptv == null) Destination.LiveChannelDetail(card.channelId) else Destination.IptvChannelDetail(card.channelId)
    when {
        player == null || !card.onNow -> nav.navigate(page)
        iptv != null -> startIptvWatch(iptv, player, gps, api, scope)
        else -> scope.launch {
            val channel = try {
                api.getLiveGuideNow(listOf(card.channelId)).firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (channel != null) startLiveWatch(channel, player, gps, api, scope) else nav.navigate(page)
        }
    }
}
