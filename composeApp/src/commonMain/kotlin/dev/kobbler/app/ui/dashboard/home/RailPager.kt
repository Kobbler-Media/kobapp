package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import kotlinx.coroutines.launch
import dev.kobbler.app.ui.components.Lucide

/**
 * A rail's page buttons, for its heading. Pointer-only: they are kept out of the focus graph so
 * keyboard and D-pad traversal still walks the cards themselves.
 */
@Composable
fun RailArrows(state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val page = { direction: Int ->
        scope.launch {
            val info = state.layoutInfo
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            state.animateScrollBy(direction * (viewport - 2 * info.beforeContentPadding).toFloat())
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RailArrow(state.canScrollBackward, Lucide.ChevronLeft, "Previous") { page(-1) }
        RailArrow(state.canScrollForward, Lucide.ChevronRight, "Next") { page(1) }
    }
}

@Composable
private fun RailArrow(enabled: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) = KobButton(
    onClick = onClick,
    size = KobButtonSize.Round,
    enabled = enabled,
    modifier = Modifier.focusProperties { canFocus = false },
) {
    Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
}

// Compose's AWT input turns Shift+wheel into a horizontal scroll; Nucleus's Tao windows pass the
// vertical delta on with Shift held, which the rail ignores and the page under it takes.
internal fun Modifier.shiftWheelScrolls(state: ScrollableState) = pointerInput(state) {
    val notchPx = 64.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll || !event.keyboardModifiers.isShiftPressed) continue
            val change = event.changes.firstOrNull { !it.isConsumed } ?: continue
            val delta = change.scrollDelta
            if (delta.x != 0f || delta.y == 0f) continue
            change.consume()
            state.dispatchRawDelta(delta.y * notchPx)
        }
    }
}
