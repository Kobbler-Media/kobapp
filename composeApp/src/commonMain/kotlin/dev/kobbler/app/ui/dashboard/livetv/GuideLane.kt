package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.dashboard.home.shiftWheelScrolls
import dev.kobbler.kobfocus.focusKey

/**
 * A strip of cards behind a label, one focus stop for the remote. [strip] is told which card
 * the ring is on, or -1.
 */
@Composable
internal fun GuideLane(
    focusKey: String,
    name: String,
    state: LazyListState,
    selected: Int,
    ringed: Boolean,
    onStep: (forward: Boolean) -> Boolean,
    onOk: () -> Unit,
    onHold: () -> Unit,
    label: @Composable () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    entryEligible: Boolean = true,
    preferredEntry: Boolean = false,
    gap: Dp = GuideCellGap,
    endPadding: Dp = 0.dp,
    onFocused: () -> Unit = {},
    strip: LazyListScope.(ring: Int) -> Unit,
) {
    val focus = rememberTvFocusState()
    val lead = with(LocalDensity.current) { LeadBefore.roundToPx() }
    val bg = KobappTheme.colors.bg
    val ring = if (ringed || (focus.isFocused && focusDecorated())) selected else -1
    LaunchedEffect(selected, focus.isFocused) {
        if (focus.isFocused && selected >= 0) state.animateScrollToItem(selected, if (selected == 0) 0 else -lead)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .focusKey(focusKey, entryEligible = entryEligible, preferredEntry = preferredEntry)
            .guideRowFocus(focus, onStep, onOk, onHold, onFocused)
            .semantics {
                contentDescription = name
                onClick { onOk(); true }
                onLongClick { onHold(); true }
            },
    ) {
        label()
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(gap),
            contentPadding = PaddingValues(end = endPadding),
            modifier = Modifier.weight(1f).fillMaxHeight().shiftWheelScrolls(state).fadeAtStart({ state.canScrollBackward }, bg),
        ) { strip(ring) }
    }
}

private val LeadBefore = 60.dp
private val LaneFade = 40.dp

internal fun Modifier.fadeAtStart(scrolled: () -> Boolean, bg: Color): Modifier = drawWithCache {
    val fade = Brush.horizontalGradient(0f to bg, 0.5f to bg.copy(alpha = 0.5f), 1f to Color.Transparent, endX = LaneFade.toPx())
    val covered = Size(LaneFade.toPx(), size.height)
    onDrawWithContent {
        drawContent()
        if (scrolled()) drawRect(fade, size = covered)
    }
}
