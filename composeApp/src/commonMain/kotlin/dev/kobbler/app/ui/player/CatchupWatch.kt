package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A programme played from the provider's archive: a title with an end, though [LiveState.channel] stays the channel it came from. */
internal const val CatchupType = "catchup"

/** One go at an archive. The server hands out an address it hasn't tried, so the player is the first to know it is dead. */
internal class CatchupTry {
    var shown = false
    var retried = false
}

/** Plays the programme on now from its beginning, or puts the channel back on when the provider hasn't kept it. */
internal fun startOverIptv(show: GuideShow, player: Player, gps: GlobalPlayerState, api: KobblerApi) {
    val channel = gps.live.channel?.iptv ?: return
    if (gps.isPreparing) return
    gps.isPreparing = true
    gps.preparingNote = "Finding the start of ${show.title}."
    gps.live.catchup = CatchupTry()
    gps.teardownScope.launch {
        player.stop()
        gps.releaseSessions(api).join()
        val opened = try {
            gps.openCatchup(player, api, show.id, show.title, whileOn = channel.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!opened && gps.mediaId == channel.id) gps.playLiveInstead(player, api)
    }
}

internal suspend fun GlobalPlayerState.playLiveInstead(player: Player, api: KobblerApi) {
    val channel = live.channel?.iptv ?: return
    abandonStart()
    isPreparing = true
    preparingNote = "Going back to live."
    openIptvChannel(channel, player, this, api, sourceId = live.stream?.id)
    if (loadingError == null && mediaId == channel.id) flashNote("This programme can't be started over, so it's playing live.")
}

internal fun backToLive(player: Player, gps: GlobalPlayerState, api: KobblerApi) {
    startIptvWatch(gps.live.channel?.iptv ?: return, player, gps, api, gps.teardownScope, sourceId = gps.live.stream?.id)
}

/** [whileOn] is what has to still be up once the provider answers. */
internal suspend fun GlobalPlayerState.openCatchup(player: Player, api: KobblerApi, programmeId: String, name: String, whileOn: String, atSec: Int = 0): Boolean {
    val channel = live.channel?.iptv ?: return false
    val url = api.catchupIptv(channel.id, programmeId, live.stream?.id).streamUrl(api) ?: return false
    if (mediaId != whileOn) return true
    isLive = false
    load(
        player = player, api = api,
        type = CatchupType, id = programmeId,
        // The server keeps no session for these: asked after its id, it would say the stream is dead.
        streamUrl = url, newSessionId = null,
        newTitle = name, newSubtitle = live.channel?.name,
        newPosterUrl = channel.iconUrl, newLogoUrl = null,
        destination = null, seekToSec = atSec,
    )
    isPreparing = false
    preparingNote = null
    playUnmuted(player)
    return true
}
