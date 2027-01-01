package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightLayer
import dev.kobbler.app.ui.components.SpotlightOnScroll
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.bottomItemKey
import dev.kobbler.app.ui.components.bottomRowKeys
import dev.kobbler.app.ui.components.hostedBackdrop

// Set on the web page: words and posters over the picture need more of it gone on a wide screen.
internal const val WideScrolledDim = 0.66f
internal const val PhoneScrolledDim = 0.5f
private val DimFrom = 80.dp
private val DimOver = 120.dp

/** How far the picture behind a page has given way to the rows scrolled over it. */
@Composable
internal fun scrolledDim(position: () -> Pair<Int, Int>): () -> Float {
    val density = LocalDensity.current
    val most = if (LocalFormFactor.current == FormFactor.Phone) PhoneScrolledDim else WideScrolledDim
    return remember(position, density, most) {
        val from = with(density) { DimFrom.toPx() }
        val over = with(density) { DimOver.toPx() }
        return@remember {
            val (first, offset) = position()
            if (first > 0) most else ((offset - from) / over).coerceIn(0f, 1f) * most
        }
    }
}

/**
 * [spotlightsFor] maps a grid item's key to what it can show: one card, or every card in
 * a rail spanning the row.
 */
@Composable
internal fun BrowseBackdrop(
    spotlight: SpotlightState,
    gridState: LazyGridState,
    touch: Boolean,
    spotlightsFor: (key: Any) -> List<Spotlight>,
) = PageSpotlight(
    spotlight, touch,
    position = remember(gridState) { { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset } },
    bottomRow = { gridState.bottomRowKeys().flatMap(spotlightsFor) },
)

/** The same behind a page of rows. */
@Composable
internal fun BrowseBackdrop(
    spotlight: SpotlightState,
    listState: LazyListState,
    touch: Boolean,
    spotlightsFor: (key: Any) -> List<Spotlight>,
) = PageSpotlight(
    spotlight, touch,
    position = remember(listState) { { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset } },
    bottomRow = { listState.bottomItemKey()?.let(spotlightsFor).orEmpty() },
)

@Composable
private fun PageSpotlight(
    spotlight: SpotlightState,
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
    val dim = scrolledDim(position)
    if (hostedBackdrop(spotlight, dim, quiet = true) || !hasSpotlight) return
    SpotlightLayer(
        spotlight = { spotlight.shown },
        dim = dim,
        modifier = Modifier.fillMaxSize(),
        quiet = true,
    )
}
