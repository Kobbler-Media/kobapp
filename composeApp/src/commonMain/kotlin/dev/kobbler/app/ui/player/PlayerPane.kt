package dev.kobbler.app.ui.player

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.IptvStreamDto
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.LocalFocusScope
import kotlinx.coroutines.CancellationException

internal enum class PlayerPane { Channels, Episodes, Streams, FindSubtitles }

/** The lists beside the picture. Every one of them replaces the controls and gives them back when it closes. */
@Composable
internal fun BoxScope.PlayerPanes(
    pane: PlayerPane?,
    state: GlobalPlayerState,
    api: KobblerApi,
    formFactor: FormFactor,
    accent: Color,
    onPickChannel: (PlayerChannel) -> Unit,
    onPickStream: (IptvStreamDto) -> Unit,
    onSubtitle: (PlaybackSubtitleTrackDto) -> Unit,
    onOpenGuide: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val id = state.mediaId ?: return
    val dismiss by rememberUpdatedState(onDismiss)
    if (pane != null) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { dismiss() } })
    when (pane) {
        PlayerPane.Channels -> LiveChannelRail(
            api = api, currentChannelId = id, accent = accent, formFactor = formFactor,
            tunersInUse = state.liveTunersInUse, tunerCount = state.liveTunerCount,
            iptv = state.mediaType == "iptv", previous = state.live.previous,
            onPick = onPickChannel,
            onOpenGuide = onOpenGuide?.let { open -> { onDismiss(); open() } },
            onDismiss = onDismiss,
        )
        PlayerPane.Episodes -> {
            val show = state.episodeShow ?: return
            val play = state.onPlayEpisode ?: return
            EpisodePanel(
                show = show, currentEpisodeId = id, accent = accent, formFactor = formFactor, canStream = api.canStream,
                onPick = { onDismiss(); play(it) }, onDismiss = onDismiss,
            )
        }
        PlayerPane.Streams -> IptvStreamPanel(api, id, state.live.stream?.id, formFactor, onPickStream, onDismiss)
        PlayerPane.FindSubtitles -> state.sessionId?.let { sid ->
            SubtitleSearchOverlay(api, state.mediaType.orEmpty(), id, sid, onDismiss, onSubtitle)
        }
        null -> Unit
    }
}

/** The providers' streams of one channel. Any of them plays the same thing; which is best is a matter of the hour. */
@Composable
private fun BoxScope.IptvStreamPanel(
    api: KobblerApi,
    channelId: String,
    playingId: String?,
    formFactor: FormFactor,
    onPick: (IptvStreamDto) -> Unit,
    onDismiss: () -> Unit,
) {
    val streams by produceState<List<IptvStreamDto>?>(null, channelId) {
        value = try {
            api.getIptvStreams(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    val phone = formFactor == FormFactor.Phone
    BoxWithConstraints(Modifier.fillMaxSize()) {
        SidePanel("streams", formFactor, if (phone) maxWidth * 0.6f else sidePanelWidth(formFactor, maxWidth), onDismiss, closeLabel = "Close streams", closeAtEnd = true) {
            PanelTitleRow("Switch stream")
            val rows = streams
            when {
                rows == null -> PanelLoading()
                rows.isEmpty() -> PanelLabel("This channel's streams couldn't be listed.")
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(5.dp, if (phone) Alignment.Bottom else Alignment.Top),
                    contentPadding = PaddingValues(top = 8.dp, bottom = if (phone) 72.dp else 24.dp),
                    reverseLayout = phone,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    itemsIndexed(rows, key = { _, it -> it.id }) { index, stream ->
                        val playing = stream.id == playingId
                        PanelRow(
                            "stream.${stream.id}", preferredEntry = playing || (playingId == null && index == 0), current = playing, chosen = phone && playing, tint = null, height = 60.dp,
                            onFocused = {}, onClick = { if (playing) onDismiss() else onPick(stream) }, lead = {},
                        ) {
                            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.Center) {
                                Text(stream.name ?: "Stream ${index + 1}", style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = KobappTheme.colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    streamFacts(stream, playing),
                                    style = KobappTheme.type.caption, color = KobappTheme.colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    val focus = LocalFocusScope.current
    LaunchedEffect(streams == null) { if (!phone && streams != null) focus.restore("streams.stream.${playingId ?: streams?.firstOrNull()?.id}", maxFrames = 60) }
}
