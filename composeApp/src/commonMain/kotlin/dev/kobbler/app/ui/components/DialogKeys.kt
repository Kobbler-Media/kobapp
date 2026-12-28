package dev.kobbler.app.ui.components

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import dev.kobbler.app.ui.navigation.backInput
import dev.kobbler.kobfocus.moveFocus

/**
 * A dialog is outside the scaffold's key handling: Android TV moves focus natively, desktop does not.
 * Composed, because a dialog's focus manager is only known inside its window.
 */
internal fun Modifier.dialogKeys(onBack: () -> Unit): Modifier = composed {
    val heldConfirm = remember { HeldConfirmSwallower(ConfirmKeyHold.held) }
    val focusManager = LocalFocusManager.current
    backInput { onBack(); true }
        .onPreviewKeyEvent(heldConfirm::onPreviewKey)
        .onPreviewKeyEvent { focusManager.moveFocus(it) }
}
