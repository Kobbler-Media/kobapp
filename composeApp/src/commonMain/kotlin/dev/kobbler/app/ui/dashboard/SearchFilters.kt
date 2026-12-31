package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.dashboard.home.browseTiles
import dev.kobbler.app.ui.dashboard.home.matching
import kotlinx.coroutines.CancellationException

/** Genre, score and year for the films and shows found, then any genre, network or studio called what was typed. */
@Composable
internal fun SearchFilters(
    session: SearchSession,
    api: KobblerApi,
    typed: String,
    kind: TitleKind,
    onBrowse: (TitleFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = KobappTheme.colors.accHome
    LaunchedEffect(session) {
        if (session.choices == null) session.choices = try {
            api.titleChoices()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val choices = session.choices ?: TitleChoices()
    val narrow = session.narrow
    LaunchedEffect(kind, choices) {
        if (narrow.genre?.let { choices.hasGenre(it, kind) } == false) session.narrow = narrow.copy(genre = null)
    }
    var open by remember { mutableStateOf<String?>(null) }
    val fields = remember(narrow, choices, kind) { narrowFields(narrow, choices.genresFor(kind)) }
    val matches = remember(choices, typed, kind) {
        browseTiles(choices, listOfNotNull("movies".takeIf { kind != TitleKind.Shows }, "tv".takeIf { kind != TitleKind.Movies }).map { MenuEntry(it) }).matching(typed)
    }
    Box(modifier) {
        FilterChipRow {
            fields.forEach { field -> FilterChip(field.title, if (field.narrowed) field.value else field.title, field.narrowed) { open = field.title } }
            matches.forEach { tile ->
                FilterChip("browse.${tile.kind}.${tile.name}", "Browse ${tile.name}", false) {
                    onBrowse(if (tile.filter.kind == TitleKind.All) tile.filter.copy(kind = kind) else tile.filter)
                }
            }
        }
    }
    fields.firstOrNull { it.title == open }?.let { field ->
        PickDialog(field, narrow, accent, onDismiss = { open = null }) {
            open = null
            session.narrow = it
        }
    }
}
