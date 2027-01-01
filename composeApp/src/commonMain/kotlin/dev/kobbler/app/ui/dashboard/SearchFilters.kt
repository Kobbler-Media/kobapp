package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.ui.components.KobButtonStyle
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
    val fields = remember(narrow, choices, kind) { narrowFields(narrow, choices.genresFor(kind)) }
    val matches = remember(choices, typed, kind) {
        browseTiles(choices, listOfNotNull("movies".takeIf { kind != TitleKind.Shows }, "tv".takeIf { kind != TitleKind.Movies }).map { MenuEntry(it) }).matching(typed)
    }
    Box(modifier) {
        FilterChipRow {
            fields.forEach { field ->
                ChoiceButton(field, narrow, { session.narrow = it }, KobButtonStyle.Ghost, label = if (field.narrowed) field.value else field.title)
            }
            matches.forEach { tile ->
                FilterChip("browse.${tile.kind}.${tile.name}", "Browse ${tile.name}", false) {
                    onBrowse(if (tile.filter.kind == TitleKind.All) tile.filter.copy(kind = kind) else tile.filter)
                }
            }
        }
    }
}
