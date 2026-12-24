package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme

/** Followed shows on now or next, wherever they are, filled out with what is usually watched. */
@Composable
internal fun GuideFavsLane(
    favs: List<GuideFav>,
    clock: GuideClock,
    selected: Int,
    ringed: Boolean,
    cardWidth: Dp,
    height: Dp,
    label: @Composable () -> Unit,
    onStep: (forward: Boolean) -> Boolean,
    onPick: (GuideFav) -> Unit,
    onMore: (GuideFav) -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
    cardModifier: (Int) -> Modifier = { Modifier },
) {
    val state = rememberLazyListState()
    GuideLane(
        focusKey = FavsRow,
        name = "Favs",
        state = state,
        selected = selected,
        ringed = ringed,
        onStep = onStep,
        onOk = { favs.getOrNull(selected)?.let(onPick) },
        onHold = { favs.getOrNull(selected)?.let(onMore) },
        label = label,
        height = height,
        modifier = modifier,
        entryEligible = false,
        gap = 6.dp,
        endPadding = 16.dp,
        onFocused = onFocused,
    ) { ring ->
        itemsIndexed(favs, key = { _, fav -> fav.key }) { index, fav ->
            GuideCard(
                title = fav.show.title,
                timing = favTiming(fav, clock),
                width = cardWidth,
                imageUrl = fav.show.imageUrl,
                fill = fav.show.tint.surface(GuideLight.Card),
                titleLines = 1,
                followed = fav.followed,
                ringed = index == ring,
                onTap = { onPick(fav) },
                onHold = { onMore(fav) },
                modifier = cardModifier(index),
            )
        }
    }
}

@Composable
private fun favTiming(fav: GuideFav, clock: GuideClock): AnnotatedString {
    val live by remember(fav, clock) { derivedStateOf { fav.show.isOn(clock.now) } }
    val accent = KobappTheme.colors.accLive
    return buildAnnotatedString {
        if (live) withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append("On now") }
        else append(guideTimeLabel(fav.show.start))
        append(", ${fav.channelName}")
    }
}

@Composable
internal fun FavsLabel(modifier: Modifier = Modifier, text: String? = "Favs") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Filled.Star, contentDescription = "Manage what you follow", tint = KobappTheme.colors.action, modifier = Modifier.size(if (text == null) 22.dp else 15.dp))
        if (text != null) Text(text, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = KobappTheme.colors.textHi)
    }
}
