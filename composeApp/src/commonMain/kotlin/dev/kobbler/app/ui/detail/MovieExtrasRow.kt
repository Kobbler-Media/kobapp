package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.MovieExtra
import dev.kobbler.app.data.formatRuntime
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.rowEdgeBleed
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.components.tvMarquee
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlin.math.roundToInt

@Composable
internal fun MovieExtrasRow(
    extras: List<MovieExtra>,
    accent: Color,
    onPlay: (MovieExtra) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.focusKeyGroup("extras").focusGroup()) {
        SectionHeading(title = "Extras", accent = accent)
        Spacer(Modifier.height(16.dp))
        val bleed = rowEdgeBleed()
        FocusEdgeSlack {
            LazyRow(
                modifier = Modifier.bleedHorizontally(bleed).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                contentPadding = PaddingValues(horizontal = bleed),
            ) {
                itemsIndexed(extras) { index, extra ->
                    ExtraCard(extra, accent, { onPlay(extra) }, Modifier.focusKey("extra.$index"))
                }
            }
        }
    }
}

@Composable
private fun ExtraCard(extra: MovieExtra, accent: Color, onClick: () -> Unit, modifier: Modifier) {
    val colors = KobappTheme.colors
    val focusState = rememberTvFocusState()
    val kind = extraKindLabel(extra.kind)
    val length = formatRuntime((extra.durationSeconds / 60).roundToInt().coerceAtLeast(1))
    Row(
        modifier = modifier
            .width(260.dp)
            .tvFocusGlow(focusState, cornerRadiusDp = 12f, scale = TvFocusScale.Standard)
            .onFocusChanged { focusState.isFocused = it.isFocused }
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(colors.elev3),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                extra.name ?: kind,
                style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textHi,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.tvMarquee(focusState.isFocused),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (extra.name != null) "$kind · $length" else "$length",
                style = KobappTheme.type.bodySm,
                color = colors.textLo,
                maxLines = 1,
            )
        }
    }
}

internal fun extraKindLabel(kind: String): String = when (kind) {
    "deleted_scene" -> "Deleted scene"
    "trailer" -> "Trailer"
    else -> "Extra"
}
