package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.ButtonWeight
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.components.PillRadius
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.focusEdgeScrollDistance
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.detail.gutterFor
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.delay

private const val SeasonFocusSelectDelayMs = 180L

private val PillHeight = 40.dp

/**
 * The strip scrolls out to both edges of the screen. What can be done to the selected season opens from
 * its own chip: a segment of it to press, or OK on a remote, where focus has already selected it.
 */
@Composable
fun SeasonTabs(
    seasons: List<Season>,
    selectedIdx: Int,
    formFactor: FormFactor,
    onSelected: (Int) -> Unit,
    entryFocus: FocusRequester? = null,
    exitDown: FocusRequester? = null,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    val gutter = gutterFor(formFactor)
    val scrollState = rememberScrollState()
    // Focus alone switches season on a remote, so browsing costs one keypress instead
    // of two. Driven by focus rather than hover so a mouse pointer never triggers it.
    val focusSelects = formFactor == FormFactor.TV
    var focusedIdx by remember { mutableStateOf(-1) }
    var menuIdx by remember { mutableStateOf(-1) }
    val density = LocalDensity.current
    var selectedSpan by remember { mutableStateOf<IntRange?>(null) }
    // A remote reveals the tab it focuses; a click or a page opened mid-show selects one
    // that may sit past the end of the strip.
    if (!focusSelects) {
        LaunchedEffect(selectedSpan, scrollState.viewportSize) {
            val span = selectedSpan ?: return@LaunchedEffect
            val gutterPx = with(density) { gutter.roundToPx() }
            // The span is measured inside the strip's padding; the scroll runs over it.
            val distance = focusEdgeScrollDistance(
                offset = (span.first - scrollState.value).toFloat(),
                size = (span.last - span.first + gutterPx * 2).toFloat(),
                containerSize = scrollState.viewportSize.toFloat(),
                margin = 0f,
                hold = false,
            )
            if (distance != 0f) scrollState.animateScrollTo(scrollState.value + distance.toInt())
        }
    }
    if (focusSelects) {
        // Keyed on the focused tab, so scrubbing past a season cancels its pending
        // commit instead of tearing the episode list down once per keypress.
        LaunchedEffect(focusedIdx) {
            if (focusedIdx < 0) return@LaunchedEffect
            delay(SeasonFocusSelectDelayMs)
            onSelected(focusedIdx)
        }
    }
    // Its own slack, and its own spec: the page above installs a vertical bring-into-view
    // rule that would otherwise be applied to this strip's horizontal axis.
    FocusEdgeSlack {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bleedHorizontally(gutter)
                .horizontalScroll(scrollState)
                .padding(horizontal = gutter)
                // Geometry picks whatever sits under the tab, which past the first few
                // seasons is an episode's menu rather than an episode. A season
                // still loading has no rows to take it, and geometry stands.
                .focusProperties {
                    onExit = {
                        when (requestedFocusDirection) {
                            FocusDirection.Down -> runCatching { exitDown?.requestFocus() }
                            FocusDirection.Right -> cancelFocusChange()
                            else -> Unit
                        }
                    }
                }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            seasons.forEachIndexed { idx, season ->
                val active = idx == selectedIdx
                val anchor = remember { FocusRequester() }
                Box(if (active) Modifier.onPlaced { selectedSpan = it.positionInParent().x.toInt().let { x -> x..x + it.size.width } } else Modifier) {
                    SeasonChip(
                        season = season,
                        active = active,
                        menu = menu != null,
                        menuOpen = menuIdx == idx,
                        remote = focusSelects,
                        onSelect = {
                            onSelected(idx)
                            if (focusSelects && menu != null) menuIdx = idx
                        },
                        onMenu = { menuIdx = idx },
                        // Entry lands on the selected season rather than whichever tab is
                        // geometrically nearest, which on a remote is always season one.
                        modifier = (if (active && entryFocus != null) Modifier.focusRequester(entryFocus) else Modifier)
                            .onFocusChanged { if (it.isFocused) focusedIdx = idx },
                        menuAnchor = anchor,
                    )
                    if (menu != null && menuIdx == idx) {
                        OptionsMenu(expanded = true, title = season.label, anchor = anchor, onClose = { menuIdx = -1 }, content = menu)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonChip(
    season: Season,
    active: Boolean,
    menu: Boolean,
    menuOpen: Boolean,
    remote: Boolean,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
    menuAnchor: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val fill = if (active) colors.textHi else colors.elev1
    val ink = if (active) colors.bg else colors.textMd
    val segment = menu && active && !remote
    Row(
        // Drawn by each chip's own row on a remote, where a clip here would cut its focus ring off.
        Modifier.height(PillHeight).then(if (remote) Modifier else Modifier.clip(KobappTheme.shapes.pill).background(fill)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier
                .focusKey("season.${season.number}")
                .then(if (segment) Modifier else Modifier.focusRequester(menuAnchor))
                .tvFocusGlow(focus, cornerRadiusDp = PillRadius, scale = TvFocusScale.Subtle)
                .clip(KobappTheme.shapes.pill)
                .then(if (remote) Modifier.background(fill) else Modifier)
                .pointerHoverIcon(PointerIcon.Hand)
                .tvClickable(focus, onSelect)
                .fillMaxHeight()
                .padding(start = 16.dp, end = if (segment) 12.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Weight is fixed across states on purpose: selection follows focus on
            // TV, and a bolder active label re-measures the row and shunts every
            // season after it sideways on each keypress.
            Text(season.label, style = KobappTheme.type.bodySm.copy(fontWeight = ButtonWeight), color = ink)
            // The same goes for the sign that OK has more to offer: every chip keeps room for it.
            if (menu && remote) Icon(Lucide.Ellipsis, null, tint = if (active) ink else Color.Transparent, modifier = Modifier.size(16.dp))
        }
        if (segment) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(ink.copy(alpha = 0.24f)))
            Box(
                Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .background(if (menuOpen) ink.copy(alpha = 0.26f) else Color.Transparent)
                    .focusKey("season.more", entryEligible = false)
                    .focusRequester(menuAnchor)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onMenu),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Ellipsis, "${season.label} options", tint = ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}
