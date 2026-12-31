package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.NamedChoice
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ChoiceList
import dev.kobbler.app.ui.components.ChoiceRow
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val TypingPauseMs = 300L

/** Every filter with what it is set to, each opening its own dialog: one list to go up and down. */
@Composable
internal fun MoreFiltersDialog(fields: List<FilterField<*>>, accent: Color, last: String?, onOpen: (FilterField<*>) -> Unit, onDismiss: () -> Unit) =
    KobDialog("More filters", onDismiss, confirmButton = { DialogButton("Done", onDismiss, "filters.done") }) {
        ChoiceList {
            fields.forEach { field ->
                ChoiceRow(
                    label = field.title,
                    detail = field.value,
                    selected = field.narrowed,
                    accent = accent,
                    focusKeyName = "field.${field.title}",
                    preferredEntry = field.title == last,
                    onClick = { onOpen(field) },
                )
            }
        }
    }

@Composable
internal fun FilterFieldDialog(
    field: FilterField<TitleFilter>,
    now: TitleFilter,
    browse: DiscoverListBrowse,
    api: KobblerApi,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (TitleFilter, done: Boolean) -> Unit,
) = when (field) {
    is FilterField.Pick -> PickDialog(field, now, accent, onDismiss) { onPick(it, true) }
    is FilterField.Several -> SeveralDialog(field, accent, onDismiss) { onPick(it, false) }
    is FilterField.Find -> FindDialog(field, browse, api, accent, onDismiss) { onPick(it, field.single) }
    is FilterField.Typed -> TypedDialog(field, onDismiss) { onPick(it, true) }
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit, key: String, enabled: Boolean = true) =
    KobButton(onClick = onClick, style = KobButtonStyle.Ghost, enabled = enabled, modifier = Modifier.focusKey(key)) {
        Text(label, color = KobappTheme.colors.textHi, style = KobappTheme.type.body)
    }

@Composable
internal fun <F> PickDialog(field: FilterField.Pick<F>, now: F, accent: Color, onDismiss: () -> Unit, onPick: (F) -> Unit) =
    KobDialog(field.title, onDismiss, confirmButton = { DialogButton("Cancel", onDismiss, "choice.cancel") }) {
        ChoiceList {
            field.choices.forEach { choice ->
                ChoiceRow(
                    label = choice.label,
                    detail = null,
                    selected = choice.filter == now,
                    accent = accent,
                    focusKeyName = "choice.${choice.label}",
                    preferredEntry = choice.filter == now,
                    onClick = { onPick(choice.filter) },
                )
            }
        }
    }

@Composable
private fun SeveralDialog(field: FilterField.Several, accent: Color, onDismiss: () -> Unit, onPick: (TitleFilter) -> Unit) =
    KobDialog(field.title, onDismiss, confirmButton = { DialogButton("Done", onDismiss, "choice.done") }) {
        ChoiceList { Toggles(field.options, field.picked, accent) { onPick(field.with(it)) } }
    }

@Composable
private fun Toggles(options: List<NamedChoice>, picked: List<Int>, accent: Color, onPick: (List<Int>) -> Unit) = options.forEach { option ->
    ChoiceRow(
        label = option.name,
        detail = null,
        selected = option.id in picked,
        accent = accent,
        focusKeyName = "choice.${option.id}",
        onClick = { onPick(if (option.id in picked) picked - option.id else picked + option.id) },
    )
}

@Composable
private fun FindDialog(
    field: FilterField.Find,
    browse: DiscoverListBrowse,
    api: KobblerApi,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (TitleFilter) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<NamedChoice>()) }
    var nothing by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        nothing = false
        if (text.isBlank()) {
            found = emptyList()
            return@LaunchedEffect
        }
        delay(TypingPauseMs)
        found = try {
            api.findNamed(field.what, text.trim())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        nothing = found.isEmpty()
    }
    val held = field.picked.map { NamedChoice(it, browse.names[field.what to it] ?: "…") }
    KobDialog(field.title, onDismiss, confirmButton = { DialogButton("Done", onDismiss, "choice.done") }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterText(text, field.hint, onDone = {}) { text = it }
            if (nothing) Text("Nothing is called that.", style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
            ChoiceList {
                Toggles(held + found.filter { it.id !in field.picked }, field.picked, accent) { ids ->
                    browse.learn(field.what, found)
                    text = ""
                    onPick(field.with(ids))
                }
            }
        }
    }
}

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
internal fun FilterText(value: String, hint: String, onDone: () -> Unit, onChange: (String) -> Unit) {
    val colors = KobappTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = colors.textLo) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onAny = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusKey("text", preferredEntry = true),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.action,
            unfocusedBorderColor = colors.line,
            focusedTextColor = colors.textHi,
            unfocusedTextColor = colors.textHi,
        ),
    )
}
