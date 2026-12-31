package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightBackdrop
import dev.kobbler.app.ui.components.SpotlightOnScroll
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.bottomItemKey
import dev.kobbler.app.ui.components.bottomRowKeys
import dev.kobbler.app.ui.components.hostedBackdrop

// Posters packed edge to edge are busier than Home's rails, so the picture fades sooner.
private const val ScrolledBrowseDim = 0.65f

// A phone's headings run past the side shade, out over whatever the picture holds.
private const val PhoneBrowseDim = 0.4f
private val BrowseDimFade = 240.dp

/**
 * [spotlightsFor] maps a grid item's key to what it can show: one card, or every card in
 * a rail spanning the row.
 */
@Composable
internal fun BrowseBackdrop(
    spotlight: SpotlightState,
    accent: Color,
    gridState: LazyGridState,
    touch: Boolean,
    spotlightsFor: (key: Any) -> List<Spotlight>,
) = PageSpotlight(
    spotlight, accent, touch,
    position = remember(gridState) { { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset } },
    bottomRow = { gridState.bottomRowKeys().flatMap(spotlightsFor) },
)

/** The same behind a page of rows. */
@Composable
internal fun BrowseBackdrop(
    spotlight: SpotlightState,
    accent: Color,
    listState: LazyListState,
    touch: Boolean,
    spotlightsFor: (key: Any) -> List<Spotlight>,
) = PageSpotlight(
    spotlight, accent, touch,
    position = remember(listState) { { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset } },
    bottomRow = { listState.bottomItemKey()?.let(spotlightsFor).orEmpty() },
)

@Composable
private fun PageSpotlight(
    spotlight: SpotlightState,
    accent: Color,
    touch: Boolean,
    position: () -> Pair<Int, Int>,
    bottomRow: () -> List<Spotlight>,
) {
    val hasSpotlight by remember(spotlight) { derivedStateOf { spotlight.shown != null } }
    if (touch) {
        SpotlightOnScroll(
            state = spotlight,
            position = position,
            atTop = { position() == 0 to 0 },
            bottomRow = bottomRow,
        )
    }
    val fadePx = with(LocalDensity.current) { BrowseDimFade.toPx() }
    val rest = if (LocalFormFactor.current == FormFactor.Phone) PhoneBrowseDim else 0f
    val dim = remember(position, fadePx, rest) {
        {
            val (first, offset) = position()
            val scrolled = if (first > 0) 1f else (offset / fadePx).coerceIn(0f, 1f)
            rest + scrolled * (ScrolledBrowseDim - rest)
        }
    }
    if (hostedBackdrop(spotlight, accent, dim) || !hasSpotlight) return
    SpotlightBackdrop(
        spotlight = { spotlight.shown },
        accent = accent,
        dim = dim,
        modifier = Modifier.fillMaxSize(),
    )
}
