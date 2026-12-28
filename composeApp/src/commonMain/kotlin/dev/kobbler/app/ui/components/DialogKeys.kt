package dev.kobbler.app.ui.components

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import dev.kobbler.app.ui.navigation.backInput

internal fun FocusManager.moveFocus(arrow: KeyEvent): Boolean {
    val direction = when (arrow.key) {
        Key.DirectionLeft -> FocusDirection.Left
        Key.DirectionRight -> FocusDirection.Right
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        else -> return false
    }
    return arrow.type == KeyEventType.KeyDown && moveFocus(direction)
}

/** For what sits outside the scaffold's key handling: Android TV moves focus natively, desktop does not. */
internal fun Modifier.arrowsMoveFocus(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    onPreviewKeyEvent(focusManager::moveFocus)
}

/** Composed, because a dialog's focus manager is only known inside its window. */
internal fun Modifier.dialogKeys(onBack: () -> Unit): Modifier = composed {
    val heldConfirm = remember { HeldConfirmSwallower(ConfirmKeyHold.held) }
    backInput { onBack(); true }
        .onPreviewKeyEvent(heldConfirm::onPreviewKey)
        .arrowsMoveFocus()
}
