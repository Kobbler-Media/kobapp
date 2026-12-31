package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey

/** A page's filters: one line that scrolls under a thumb, or as many as they need elsewhere. */
@Composable
internal fun FilterChipRow(chips: @Composable () -> Unit) {
    val spacing = Arrangement.spacedBy(8.dp)
    if (LocalFormFactor.current == FormFactor.Phone) {
        val gutter = KobappTheme.dimens.pageGutterPhone
        Row(
            Modifier.runPastEnd(gutter).horizontalScroll(rememberScrollState()).padding(end = gutter),
            horizontalArrangement = spacing,
            verticalAlignment = Alignment.CenterVertically,
        ) { chips() }
    } else {
        FlowRow(horizontalArrangement = spacing, verticalArrangement = spacing, itemVerticalAlignment = Alignment.CenterVertically) { chips() }
    }
}

@Composable
internal fun FilterChip(key: String, label: String, narrowed: Boolean, accent: Color, onClick: () -> Unit) = KobChip(
    text = label,
    style = if (narrowed) KobChipStyle.AccentTint else KobChipStyle.Default,
    accent = accent,
    modifier = (if (LocalFormFactor.current == FormFactor.Phone) Modifier.minimumInteractiveComponentSize() else Modifier)
        .focusKey("filter.$key", entryEligible = false),
    onClick = onClick,
)

/** Scrolls out to the screen's edge, over the page's gutter, instead of stopping short of it. */
private fun Modifier.runPastEnd(gutter: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.offset(horizontal = gutter.roundToPx()))
    layout(constraints.constrainWidth(placeable.width - gutter.roundToPx()), placeable.height) { placeable.placeRelative(0, 0) }
}
