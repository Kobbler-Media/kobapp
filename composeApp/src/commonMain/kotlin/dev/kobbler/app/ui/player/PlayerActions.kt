package dev.kobbler.app.ui.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KeepState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobplayer.DiscKey
import dev.kobbler.kobplayer.ui.MoreItem
import dev.kobbler.kobplayer.ui.PlayerAction
import dev.kobbler.kobplayer.ui.PlayerChrome

@Composable
internal fun playerActions(
    state: GlobalPlayerState,
    onDiscMenu: ((DiscKey) -> Unit)?,
    live: LiveView?,
    record: RecordControl?,
    previous: PlayerChannel?,
    canPickEpisode: Boolean,
    onLast: () -> Unit,
    onChannels: () -> Unit,
    onEpisodes: () -> Unit,
    onStreams: () -> Unit,
    onLive: () -> Unit,
): List<PlayerAction> = buildList {
    if (live != null) {
        record?.let {
            add(
                PlayerAction(
                    "record", if (it.recording) "Stop recording" else "Record", if (it.recording) Icons.Outlined.StopCircle else Icons.Rounded.FiberManualRecord, it.toggle,
                    enabled = it.enabled, tint = KobappTheme.colors.err, wordOnPhone = true,
                ),
            )
        }
        live.startOver?.let { add(PlayerAction("startover", "Start over", Icons.Outlined.RestartAlt, it)) }
        previous?.let { add(PlayerAction("last", "Back to ${it.name}", Icons.AutoMirrored.Outlined.Undo, onLast, wordOnPhone = true, word = it.name)) }
        add(PlayerAction("channels", "Channels", Icons.AutoMirrored.Outlined.List, onChannels, wordOnPhone = true))
        if (state.mediaType == "iptv" && state.live.streamCount > 1) add(PlayerAction("streams", "Switch stream", Icons.Outlined.SwapHoriz, onStreams, trailing = true))
        return@buildList
    }
    if (onDiscMenu != null) {
        add(PlayerAction("popupmenu", "Pop-up menu", Icons.Outlined.Album, { onDiscMenu(DiscKey.PopupMenu) }, wordOnPhone = true))
        add(PlayerAction("topmenu", "Top menu", Icons.Outlined.Home, { onDiscMenu(DiscKey.TopMenu) }, wordOnPhone = true))
    }
    if (state.mediaType == CatchupType) add(PlayerAction("live", "Back to live", Icons.Outlined.LiveTv, onLive, wordOnPhone = true))
    state.onSkipNext?.let { add(PlayerAction("next", "Next episode", Icons.Outlined.SkipNext, it, wordOnPhone = true)) }
    if (canPickEpisode) add(PlayerAction("episodes", "Episodes", Icons.AutoMirrored.Outlined.List, onEpisodes, wordOnPhone = true))
}

internal fun moreItems(state: GlobalPlayerState, api: KobblerApi, onEditSkips: () -> Unit): List<MoreItem> = buildList {
    state.onSwitchStream?.takeIf { state.isDebrid }?.let { add(MoreItem("switchstream", "Switch stream", pictureName(state) ?: "Choose", it)) }
    val session = state.sessionId?.takeIf { state.isDebrid && api.canWant }
    if (session != null) {
        val kept = state.keeps[session]
        add(MoreItem("keep", "Keep in library", if (kept == null) "Not kept" else keepLabel(kept), { state.keep(api, session) }, enabled = kept == null || kept.state == KeepState.Failed))
    }
    when (state.skipTarget(api)) {
        is SkipTarget.OfRecording -> add(MoreItem("editskips", "Edit ad breaks", state.skipSegments.count { it.segmentType == "ad_break" }.let { if (it == 0) "None" else "$it marked" }, onEditSkips))
        is SkipTarget.OfFile -> add(MoreItem("editskips", "Edit skip points", skipNames(state.skipSegments), onEditSkips))
        null -> Unit
    }
}

/** What is actually playing, for whoever wonders why it looks the way it does. */
internal fun playingLine(state: GlobalPlayerState): String? {
    val stream = state.live.stream
    if (stream != null) return listOfNotNull(stream.qualityLabel, stream.providerName).joinToString(", ").ifEmpty { null }
    val method = when (state.sessionMethod) {
        null -> null
        "transcode" -> "converted by the server"
        "remux" -> "repackaged by the server"
        else -> "the file as it is"
    }
    return listOfNotNull(pictureName(state), method).joinToString(", ").ifEmpty { null }
}

private fun pictureName(state: GlobalPlayerState): String? = state.videoHeight?.let { h -> state.videoWidth?.let { w -> resolutionName(w, h) } }

private fun skipNames(segments: List<SkipSegment>): String =
    segments.filter(::isVisibleSkipSegment).map { segmentName(it.segmentType).lowercase() }.distinct().joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "None" }

private fun resolutionName(width: Int, height: Int): String = when {
    width >= 3200 || height >= 1800 -> "4K"
    width >= 1800 || height >= 1000 -> "1080p"
    width >= 1200 || height >= 700 -> "720p"
    else -> "${height}p"
}

/** Back on whatever [cornerPrompt] shows: the answer that leaves playback alone. Null with nothing to answer. */
internal fun declineCornerPrompt(state: GlobalPlayerState, prompt: PromptState): (() -> Unit)? = when {
    state.handoff != null -> state::stayHere
    state.resumeOffer != null -> state::dismissResumeOffer
    prompt.showing != null -> prompt::dismiss
    else -> null
}

/** The one thing in the corner, in the order it matters: another device's place first, a skip last. */
internal fun cornerPrompt(
    state: GlobalPlayerState,
    prompt: PromptState,
    next: Triple<Int, Int, Episode>?,
    chrome: PlayerChrome,
    cues: List<ThumbnailCue>,
    seekTo: (Long) -> Unit,
    onSkip: (Long?) -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
): (@Composable (focus: Modifier, compact: Boolean) -> Unit)? {
    val handoff = state.handoff
    val resumeAt = state.resumeOffer
    val skipped = prompt.skipped
    val offer = prompt.showing
    return when {
        handoff != null -> { focus, _ ->
            HandoffCard(
                progress = handoff, otherEpisode = handoff.mediaId != state.mediaId, stayCountdown = state.handoffStayCountdown, chrome = chrome,
                onJump = { state.followHandoff(seekToMs = seekTo, play = onPlay) }, onStay = { state.stayHere() }, jumpModifier = focus,
            )
        }
        resumeAt != null -> { focus, _ ->
            ResumeOfferCard(
                atSeconds = resumeAt, countdown = state.resumeOfferCountdown, chrome = chrome,
                thumbnail = if (cues.isEmpty()) null else { { ThumbnailFrame(cues = cues, atMs = resumeAt * 1000L, width = 132.dp) } },
                onResume = { state.acceptResumeOffer(seekTo) }, onCancel = { state.dismissResumeOffer() }, onChoosing = { state.resumeOfferHeld = true }, resumeModifier = focus,
            )
        }
        skipped != null -> { _, _ -> AutoSkipNote(skipped, chrome) { prompt.goBack(seekTo) } }
        offer is Offer.Skip -> { focus, _ -> SkipPrompt(offer, focus, chrome) { onSkip(offer.toMs) } }
        offer is Offer.Next -> { focus, compact ->
            if (compact) NextPill(focus, chrome, onNext)
            else NextEpisodeCard(
                next?.third, next?.let { (season, _, episode) -> state.episodeShow?.seasons?.getOrNull(season)?.let { "S${it.number} E${episode.number}" } },
                prompt.countdown, offer.atEnd, focus, chrome, onNext, prompt::dismiss, prompt::hold,
            )
        }
        else -> null
    }
}
