package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Instant

private val EmptyCardWidth = 300.dp

/**
 * One channel as a strip of cards that swipes on its own. [at] is the time the page as a
 * whole is showing (null is now): the strip goes there when it changes.
 */
@Composable
internal fun ChannelLane(
    focusKey: String,
    name: String,
    cells: List<GuideCell>,
    clock: GuideClock,
    at: () -> Instant?,
    height: Dp,
    follows: Follows,
    label: @Composable () -> Unit,
    onPick: (GuideCell?) -> Unit,
    onMore: (GuideCell?) -> Unit,
    modifier: Modifier = Modifier,
    isRecording: (GuideCell) -> Boolean = { false },
    genre: String? = null,
    preferredEntry: Boolean = false,
    onFocused: () -> Unit = {},
) {
    fun indexNow() = cellIndexAt(cells, at() ?: clock.now).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = remember { indexNow() })
    LaunchedEffect(cells, state) {
        var shown = state.firstVisibleItemIndex
        var time = at()
        snapshotFlow { at() to indexNow() }.collect { (next, index) ->
            // The clock moving on only carries a strip that was left where it was put.
            if (index != shown && (next != time || state.firstVisibleItemIndex == shown)) state.scrollToItem(index)
            time = next
            shown = index
        }
    }
    var cursor by remember { mutableStateOf<Instant?>(null) }
    val selected by remember(cells) { derivedStateOf { cellIndexAt(cells, liveCursor(cursor, clock.now) ?: clock.now) } }
    GuideLane(
        focusKey = focusKey,
        name = name,
        state = state,
        selected = if (cells.isEmpty()) 0 else selected,
        ringed = false,
        onStep = { forward ->
            val next = stepCursor(cells, cursor, clock.now, forward)
            if (next != null) cursor = next.time
            next != null || forward
        },
        onOk = { onPick(cells.getOrNull(selected)) },
        onHold = { onMore(cells.getOrNull(selected)) },
        label = label,
        height = height,
        modifier = modifier,
        preferredEntry = preferredEntry,
        endPadding = 16.dp,
        onFocused = onFocused,
    ) { ring ->
        if (cells.isEmpty()) {
            item(key = "none") {
                NoListingsCell(
                    selected = ring == 0,
                    modifier = Modifier.width(EmptyCardWidth).guidePointer(onHold = { onMore(null) }, onTap = { onPick(null) }),
                )
            }
        }
        itemsIndexed(cells, key = { _, cell -> cell.id }) { index, cell ->
            ProgrammeCard(
                cell = cell,
                clock = clock,
                followed = follows.isFollowed(cell),
                recording = isRecording(cell),
                dimmed = genre != null && !cell.isOfGenre(genre),
                ringed = index == ring,
                onTap = { onPick(cell) },
                onHold = { onMore(cell) },
            )
        }
    }
}
