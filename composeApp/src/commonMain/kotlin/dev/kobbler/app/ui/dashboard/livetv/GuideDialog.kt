package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.ConfirmKeyHold
import dev.kobbler.app.ui.components.HeldConfirmSwallower
import dev.kobbler.app.ui.navigation.backInput
import dev.kobbler.kobfocus.FocusScope
import dev.kobbler.kobfocus.LocalFocusScope

@Composable
internal fun GuideDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    GuideWindow(onDismiss) { Column(Modifier.verticalScroll(rememberScrollState()), content = content) }

/**
 * A window over the guide: a sheet from the bottom on a phone, a card elsewhere. A dialog is
 * outside the scaffold's key handling, which is what turns arrows into focus moves on desktop
 * and routes BACK; Android TV does both natively.
 */
@Composable
internal fun GuideWindow(onDismiss: () -> Unit, content: @Composable (height: Dp) -> Unit) {
    val phone = LocalFormFactor.current == FormFactor.Phone
    // Its own memory: the page's must still name the row this was opened from.
    val focusScope = remember { FocusScope() }
    val heldConfirm = remember { HeldConfirmSwallower(ConfirmKeyHold.held) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focusManager = LocalFocusManager.current
        CompositionLocalProvider(LocalFocusScope provides focusScope) {
            BoxWithConstraints(
                contentAlignment = if (phone) Alignment.BottomCenter else Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                    .backInput { onDismiss(); true }
                    .onPreviewKeyEvent { event ->
                        if (heldConfirm.onPreviewKey(event)) return@onPreviewKeyEvent true
                        val direction = when (event.key) {
                            Key.DirectionLeft -> FocusDirection.Left
                            Key.DirectionRight -> FocusDirection.Right
                            Key.DirectionUp -> FocusDirection.Up
                            Key.DirectionDown -> FocusDirection.Down
                            else -> null
                        }
                        direction != null && event.type == KeyEventType.KeyDown && focusManager.moveFocus(direction)
                    },
            ) {
                Box(
                    Modifier
                        .then(if (phone) Modifier.fillMaxWidth() else Modifier.padding(24.dp).widthIn(max = 520.dp).fillMaxWidth())
                        .heightIn(max = 640.dp)
                        .clip(if (phone) KobappTheme.shapes.sheet else KobappTheme.shapes.modal)
                        .background(KobappTheme.colors.elev1)
                        .pointerInput(Unit) { detectTapGestures { } },
                ) { content(this@BoxWithConstraints.maxHeight) }
            }
        }
    }
}
