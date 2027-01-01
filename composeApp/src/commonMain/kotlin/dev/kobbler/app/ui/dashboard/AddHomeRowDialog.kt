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
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.HomeRowSetting
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val TitleFilter.rowName: String
    get() = listOfNotNull(list.title, genre, kind.label.takeIf { kind != TitleKind.All }).joinToString(" ")

/** Lists an admin can turn into rows of Home, and those they have just turned. */
@Stable
internal class HomeRowAdding {
    var asked by mutableStateOf<Pair<TitleFilter, String>?>(null)
    var added by mutableStateOf(emptySet<TitleFilter>())
}

/** Null for whoever may not change Home. */
@Composable
internal fun rememberHomeRowAdding(api: KobblerApi): HomeRowAdding? {
    if (!api.isAdmin) return null
    val adding = remember { HomeRowAdding() }
    adding.asked?.let { (filter, name) ->
        AddHomeRowDialog(filter, name, api, onDismiss = { adding.asked = null }) {
            adding.added += filter
            adding.asked = null
        }
    }
    return adding
}

@Composable
internal fun AddToHomeButton(adding: HomeRowAdding, filter: TitleFilter, name: String, style: KobButtonStyle = KobButtonStyle.Ghost) {
    val added = filter in adding.added
    KobButton(
        text = if (added) "On Home" else "Add to Home",
        onClick = { if (!added) adding.asked = filter to name },
        style = style,
        size = KobButtonSize.Small,
        icon = if (added) Lucide.Check else Lucide.Plus,
        modifier = Modifier.focusKey("add-to-home", entryEligible = false),
    )
}

/** Keeps a list, narrowed as it is, as a row at the top of the discover rows on everyone's Home. */
@Composable
private fun AddHomeRowDialog(filter: TitleFilter, name: String, api: KobblerApi, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val colors = KobappTheme.colors
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(name) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val save = {
        saving = true
        failed = false
        scope.launch {
            try {
                api.setHomeRows(listOf(HomeRowSetting(title = title.trim(), list = filter.list.param, params = filter.params())) + api.getHomeRows())
                onSaved()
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
            KobButton(text = if (saving) "Saving…" else "Save", onClick = save, style = KobButtonStyle.Primary, enabled = !saving && title.isNotBlank(), modifier = Modifier.focusKey("home.save"))
        },
        dismissButton = {
            KobButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.focusKey("home.cancel"))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Everyone on this server gets a row of this list, filtered as it is now.", style = KobappTheme.type.bodySm, color = colors.textMd)
            FilterText(title, "Name", onDone = save) { title = it }
            if (failed) Text("Could not save the row.", style = KobappTheme.type.bodySm, color = colors.err)
        }
    }
}
