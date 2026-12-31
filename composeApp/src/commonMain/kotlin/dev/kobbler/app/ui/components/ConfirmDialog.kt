package dev.kobbler.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKey

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    danger: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = KobappTheme.colors
    KobDialog(
        title = title,
        onDismiss = onDismiss,
        confirmButton = {
            KobButton(
                text = confirmLabel,
                onClick = onConfirm,
                style = if (danger) KobButtonStyle.Danger else KobButtonStyle.Primary,
                modifier = Modifier.focusKey("confirm.action"),
            )
        },
        dismissButton = {
            // Cancel, not the action: an OK pressed by habit must not be what deletes something.
            KobButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.focusKey("confirm.cancel", preferredEntry = true),
            )
        },
    ) { Text(body, color = colors.textMd, style = KobappTheme.type.body) }
}
