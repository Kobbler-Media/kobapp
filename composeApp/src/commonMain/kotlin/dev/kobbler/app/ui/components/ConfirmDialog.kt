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
                onClick = onConfirm,
                style = KobButtonStyle.Accent,
                modifier = Modifier.focusKey("confirm.action"),
                accent = if (danger) colors.err else colors.accSet,
            ) { Text(confirmLabel, color = colors.bg, style = KobappTheme.type.body) }
        },
        dismissButton = {
            // Cancel, not the action: an OK pressed by habit must not be what deletes something.
            KobButton(
                onClick = onDismiss,
                style = KobButtonStyle.Ghost,
                modifier = Modifier.focusKey("confirm.cancel", preferredEntry = true),
            ) { Text("Cancel", color = colors.textHi, style = KobappTheme.type.body) }
        },
    ) { Text(body, color = colors.textMd, style = KobappTheme.type.body) }
}
