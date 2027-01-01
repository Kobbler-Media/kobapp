package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.localToday
import dev.kobbler.app.offline.OfflineItem
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.ButtonWeight
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.WatchBar
import dev.kobbler.app.ui.components.WatchedMark
import dev.kobbler.app.ui.offline.OfflineBadge
import dev.kobbler.app.ui.offline.stateLabel

internal enum class EpisodeHere { Yes, Streams, Wanted, Coming, No }

internal val StillRadius = 10.dp

internal const val StillTag = "still"

private val Shade = Color(0xFF0C0A08)

/** An episode's picture and all a row says about its state: what isn't here steps back, and says why. */
@Composable
internal fun EpisodeThumbnail(
    episode: Episode,
    art: String?,
    accent: Color,
    artTone: Color,
    watched: Boolean,
    state: EpisodeHere,
    offline: OfflineItem?,
    playShown: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val progress = episode.watchProgress?.takeIf { it > 0f && it < 1f }
    Box(modifier.testTag(StillTag).aspectRatio(16f / 9f).clip(RoundedCornerShape(StillRadius)).background(colors.elev1)) {
        StripedArt(
            art, accent, tone = artTone,
            modifier = Modifier.fillMaxSize().alpha(
                when (state) {
                    EpisodeHere.Yes -> 1f
                    EpisodeHere.Streams, EpisodeHere.Wanted -> 0.8f
                    EpisodeHere.Coming, EpisodeHere.No -> 0.45f
                },
            ),
        )
        if (playShown) {
            val phone = LocalFormFactor.current == FormFactor.Phone
            Box(
                Modifier.align(Alignment.Center).size(if (phone) 36.dp else 44.dp).background(Shade.copy(alpha = if (phone) 0.5f else 0.66f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Play, null, tint = colors.textHi, modifier = Modifier.padding(start = 2.dp).size(if (phone) 17.dp else 20.dp))
            }
        }
        val tag = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = if (progress != null) 10.dp else 6.dp)
        when {
            offline != null && offline.state != OfflineState.Complete -> StillLabel(stateLabel(offline), tag)
            state == EpisodeHere.Streams -> StillLabel("Stream", tag)
            state == EpisodeHere.Wanted -> StillLabel("Wanted", tag, fill = colors.accWanted, ink = colors.bg)
            state == EpisodeHere.Coming -> StillLabel(airsLabel(episode), tag)
            state == EpisodeHere.No -> StillLabel("Missing", tag)
        }
        if (offline?.state == OfflineState.Complete) OfflineBadge(Modifier.align(Alignment.TopStart).padding(6.dp), label = null)
        if (watched && state != EpisodeHere.Coming) WatchedMark(Modifier.align(Alignment.TopEnd).padding(6.dp))
        if (progress != null) WatchBar(progress, Modifier.align(Alignment.BottomCenter))
    }
}

private fun airsLabel(episode: Episode): String =
    episode.airDate?.takeIf { it > localToday() }?.let { "Airs ${dayMonth(it)}" } ?: "Not out yet"

@Composable
private fun StillLabel(text: String, modifier: Modifier, fill: Color = Shade.copy(alpha = 0.78f), ink: Color = KobappTheme.colors.textHi) = Text(
    text,
    style = KobappTheme.type.caption.copy(fontWeight = ButtonWeight),
    color = ink,
    maxLines = 1,
    modifier = modifier.background(fill, KobappTheme.shapes.small).padding(horizontal = 8.dp, vertical = 2.dp),
)
