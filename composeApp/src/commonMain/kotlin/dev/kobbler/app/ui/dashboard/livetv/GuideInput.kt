package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import dev.kobbler.app.ui.components.ConfirmKeyHold
import dev.kobbler.app.ui.components.TvFocusState
import dev.kobbler.app.ui.components.isConfirm
import dev.kobbler.app.ui.navigation.LocalArrowInterceptors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One focus stop for a whole row of programmes. Left and right step along it, OK and OK held
 * act on where it stands. [onStep] returns false at an end, which lets the press leave the
 * row. A stop per programme would lose the remote whenever the one it held scrolled away.
 */
@Composable
internal fun Modifier.guideRowFocus(
    focus: TvFocusState,
    onStep: (forward: Boolean) -> Boolean,
    onOk: () -> Unit,
    onHold: () -> Unit,
    onFocused: () -> Unit = {},
): Modifier {
    val arrows = LocalArrowInterceptors.current
    val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    val ok by rememberUpdatedState(onOk)
    val hold by rememberUpdatedState(onHold)
    val press = remember(scope, holdMs) { ConfirmPress(scope, holdMs) }
    val onArrow = remember {
        { key: Key ->
            when (key) {
                Key.DirectionRight -> step(true)
                Key.DirectionLeft -> step(false)
                else -> false
            }
        }
    }
    DisposableEffect(arrows) { onDispose { arrows.release(onArrow) } }
    return this
        .onFocusChanged {
            if (it.isFocused == focus.isFocused) return@onFocusChanged
            focus.isFocused = it.isFocused
            if (it.isFocused) {
                arrows.claim(onArrow)
                onFocused()
            } else {
                arrows.release(onArrow)
                press.cancel()
            }
        }
        .onKeyEvent { event ->
            when {
                event.isConfirm() -> {
                    val repeated = ConfirmKeyHold.held
                    ConfirmKeyHold.track(event)
                    if (event.type == KeyEventType.KeyUp) press.up { ok() } else if (!repeated) press.down { hold() }
                    true
                }
                else -> event.type == KeyEventType.KeyDown && onArrow(event.key)
            }
        }
        .focusable()
}

private class ConfirmPress(private val scope: CoroutineScope, private val holdMs: Long) {
    private var pending: Job? = null

    fun down(onHold: () -> Unit) {
        cancel()
        pending = scope.launch {
            delay(holdMs)
            pending = null
            onHold()
        }
    }

    fun up(onClick: () -> Unit) {
        if (pending == null) return
        cancel()
        onClick()
    }

    fun cancel() {
        pending?.cancel()
        pending = null
    }
}

/** A tap, and a long press or right click, at a place in a row the remote reaches another way. */
@Composable
internal fun Modifier.guidePointer(onHold: (Offset) -> Unit, onTap: (Offset) -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    return this
        .pointerHoverIcon(PointerIcon.Hand)
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                        event.changes.forEach { it.consume() }
                        hold(event.changes.first().position)
                    }
                }
            }
        }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { hold(it) }, onTap = { tap(it) }) }
}
