package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.kobfocus.focusKey

@Composable
private fun DialogButton(label: String, onClick: () -> Unit, key: String, enabled: Boolean = true) =
    KobButton(text = label, onClick = onClick, enabled = enabled, modifier = Modifier.focusKey(key))

@Composable
internal fun <F> TypedDialog(field: FilterField.Typed<F>, onDismiss: () -> Unit, onPick: (F) -> Unit) {
    var text by remember { mutableStateOf(field.text.orEmpty()) }
    val typed = remember(text, field) { field.with(text) }
    val save = { typed?.let(onPick) ?: Unit }
    KobDialog(
        title = field.title,
        onDismiss = onDismiss,
        confirmButton = { DialogButton("Save", save, "typed.save", enabled = typed != null) },
        dismissButton = { DialogButton("Cancel", onDismiss, "typed.cancel") },
    ) {
        FilterText(text, field.hint, onDone = save) { text = it }
    }
}

@Composable
internal fun FilterText(value: String, hint: String, onDone: () -> Unit, key: String = "text", numeric: Boolean = false, onChange: (String) -> Unit) {
    val colors = KobappTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = colors.textLo, style = KobappTheme.type.bodySm, maxLines = 1) },
        textStyle = KobappTheme.type.body,
        shape = KobappTheme.shapes.card,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onAny = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusKey(key, preferredEntry = key == "text"),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.action,
            unfocusedBorderColor = colors.line,
            focusedTextColor = colors.textHi,
            unfocusedTextColor = colors.textHi,
        ),
    )
}
