package dev.kobbler.app.ui.player

import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

fun startIptvWatch(
    channel: IptvChannel,
    player: Player?,
    gps: GlobalPlayerState,
    api: KobblerApi,
    scope: CoroutineScope,
) {
    if (player == null || gps.isPreparing) return
    gps.isPreparing = true
    gps.preparingNote = "Probing live sources — this can take up to a minute."
    gps.isFullscreen = true
    scope.launch { openIptvChannel(channel, player, gps, api, sourceId = null) }
}

/** Moves a playing provider channel to another, or to another stream of the same one. The old picture stays until there is a new one. */
internal suspend fun switchIptvChannel(channel: IptvChannel, player: Player, gps: GlobalPlayerState, api: KobblerApi, sourceId: String? = null) {
    if (gps.mediaId == channel.id && sourceId == null) return
    gps.live.changingTo = channel.forPlayer()
    openIptvChannel(channel, player, gps, api, sourceId)
}

/** The provider stream after the one that failed; round to the first when it was the last. */
internal suspend fun tryNextStream(gps: GlobalPlayerState, player: Player, api: KobblerApi) {
    val channel = gps.live.channel?.iptv ?: return
    val streams = try {
        api.getIptvStreams(channel.id)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return
    }
    if (streams.isEmpty()) return
    val at = streams.indexOfFirst { it.id == gps.live.stream?.id }.coerceAtLeast(0)
    switchIptvChannel(channel, player, gps, api, streams[(at + 1) % streams.size].id)
}

private suspend fun openIptvChannel(channel: IptvChannel, player: Player, gps: GlobalPlayerState, api: KobblerApi, sourceId: String?) {
    val previousSessionId = gps.sessionId
    gps.sessionId = null
    gps.liveSessionId = null
    gps.mediaType = "iptv"
    gps.mediaId = channel.id
    gps.title = channel.name
    gps.subtitle = channel.nowPlaying?.title
    gps.posterUrl = channel.iconUrl
    gps.logoUrl = null
    gps.detailDestination = null
    gps.chapters = emptyList()
    gps.skipSegments = emptyList()
    gps.thumbnailsUrl = null
    gps.trackLoudness = emptyMap()
    gps.serverAudioTracks = emptyList()
    gps.selectedServerAudioIndex = null
    gps.serverSubtitleTracks = emptyList()
    gps.selectedServerSubtitleTrackId = null
    gps.isLive = true
    gps.loadingError = null
    gps.live.opening(channel.forPlayer(), channel.sourceCount.toInt())
    try {
        // Awaited: the server answers a channel it is already playing with that same
        // session, which a close landing after the open would then end.
        previousSessionId?.let { api.closeSession(it) }
        val session = api.playIptvChannel(channel.id, sourceId)
        if (gps.mediaId != channel.id) return

        val relUrl = session.playlistUrl ?: session.directUrl
            ?: throw IllegalStateException("Server returned no stream URL (session_id=${session.sessionId})")
        gps.live.tuned(channel.forPlayer())
        gps.live.stream = session.source
        gps.live.streamCount = maxOf(session.sourceCount, channel.sourceCount.toInt())
        gps.load(
            player = player, api = api,
            type = "iptv", id = channel.id,
            streamUrl = if (relUrl.startsWith("http")) relUrl else "${api.apiUrl}$relUrl",
            newSessionId = session.sessionId,
            newTitle = channel.name, newSubtitle = session.now?.title ?: channel.nowPlaying?.title,
            newPosterUrl = channel.iconUrl, newLogoUrl = null,
            destination = null,
        )
        gps.playUnmuted(player)
    } catch (e: Exception) {
        if (gps.mediaId == channel.id) {
            gps.live.changingTo = null
            gps.failWith(e, listOf(
                "Channel: ${channel.name}",
                "ID: ${channel.id}",
                "Endpoint: ${api.apiUrl}/api/v1/admin/iptv/sessions",
            ))
        }
    } finally {
        if (gps.mediaId == channel.id) {
            gps.isPreparing = false
            gps.preparingNote = null
        }
    }
}
