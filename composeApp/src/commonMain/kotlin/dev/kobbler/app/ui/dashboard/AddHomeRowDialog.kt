package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.HomeRowSetting
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Keeps a list, narrowed as it is, as a row at the top of the discover rows on everyone's Home. */
@Composable
internal fun AddHomeRowDialog(filter: TitleFilter, api: KobblerApi, onDismiss: () -> Unit) {
    val colors = KobappTheme.colors
    val scope = rememberCoroutineScope()
    var title by remember {
        mutableStateOf(listOfNotNull(filter.list.title, filter.genre, filter.kind.label.takeIf { filter.kind != TitleKind.All }).joinToString(" "))
    }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val save = {
        saving = true
        failed = false
        scope.launch {
            try {
                api.setHomeRows(listOf(HomeRowSetting(title = title.trim(), list = filter.list.param, params = filter.params())) + api.getHomeRows())
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                saving = false
            }
        }
        Unit
    }
    KobDialog(
        title = "Add to Home",
        onDismiss = onDismiss,
        confirmButton = {
            KobButton(onClick = save, style = KobButtonStyle.Accent, accent = colors.action, enabled = !saving && title.isNotBlank(), modifier = Modifier.focusKey("home.save")) {
                Text(if (saving) "Saving…" else "Save", color = colors.onAction, style = KobappTheme.type.body)
            }
        },
        dismissButton = {
            KobButton(onClick = onDismiss, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("home.cancel")) {
                Text("Cancel", color = colors.textHi, style = KobappTheme.type.body)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Everyone on this server gets a row of this list, filtered as it is now.", style = KobappTheme.type.bodySm, color = colors.textMd)
            FilterText(title, "Name", onDone = save) { title = it }
            if (failed) Text("Could not save the row.", style = KobappTheme.type.bodySm, color = colors.err)
        }
    }
}
