package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.detail.episodeTag
import dev.kobbler.app.ui.detail.rowEndsHere
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

/** The episodes either side of this one: side by side on every page, without their stills where it is narrow. */
@Composable
internal fun EpisodeNeighbours(
    previous: Pair<Season, Episode>?,
    next: Pair<Season, Episode>?,
    fallbackArt: String?,
    accent: Color,
    onOpen: (String) -> Unit,
) {
    val phone = LocalFormFactor.current == FormFactor.Phone
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).focusKeyGroup("neighbours").rowEndsHere(),
        horizontalArrangement = Arrangement.spacedBy(if (phone) 8.dp else 12.dp),
    ) {
        listOf("Previous" to previous, "Next" to next).forEach { (label, at) ->
            if (at != null) NeighbourCard(label, at.first, at.second, fallbackArt.takeUnless { phone }, accent, !phone, onOpen, Modifier.weight(1f, fill = phone).fillMaxHeight())
        }
    }
}

@Composable
private fun NeighbourCard(
    label: String,
    season: Season,
    episode: Episode,
    fallbackArt: String?,
    accent: Color,
    pictured: Boolean,
    onOpen: (String) -> Unit,
    modifier: Modifier,
) {
    val id = episode.id ?: return
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val radius = KobappTheme.dimens.r3
    Row(
        modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .focusKey("episode.$id")
            .tvFocusGlow(focus, radius.value, TvFocusScale.Subtle)
            .clip(RoundedCornerShape(radius))
            .background(colors.elev1)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null) { onOpen(id) }
            .padding(if (pictured) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pictured) StripedArt(episode.thumbnailUrl ?: fallbackArt, accent, Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(StillRadius)))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("$label · ${episodeTag(season.number, episode.number)}", style = KobappTheme.type.bodySm, color = colors.textLo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(episode.title, style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold), color = colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
