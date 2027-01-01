package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Tells the open title page of every turn of the wheel, so one over the rail or the pinned bar moves it as on the web. */
internal class PageWheel {
    var page: PageTopHold? = null
        private set

    @Composable
    fun Track(hold: PageTopHold) = DisposableEffect(hold) {
        page = hold
        onDispose { if (page === hold) page = null }
    }
}

internal val LocalPageWheel = staticCompositionLocalOf { PageWheel() }

internal fun Modifier.wheelTurns(wheel: PageWheel): Modifier = pointerInput(wheel) {
    val notchPx = 64.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll || event.keyboardModifiers.isShiftPressed || event.keyboardModifiers.isCtrlPressed) continue
            val stray = event.changes.firstOrNull { !it.isConsumed }?.scrollDelta?.y ?: 0f
            wheel.page?.onWheel(stray * notchPx)
        }
    }
}
