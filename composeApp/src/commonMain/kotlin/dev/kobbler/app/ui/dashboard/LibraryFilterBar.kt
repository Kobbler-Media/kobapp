package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryFilter
import dev.kobbler.app.data.LibraryKind
import dev.kobbler.app.data.LibraryScope
import dev.kobbler.app.data.LibrarySort
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.SegmentedFilter

internal val LibraryFilterSaver = listSaver<LibraryFilter, String?>(
    save = { listOf(it.scope.name, it.sort.name, it.genre, it.name) },
    restore = { (scope, sort, genre, name) ->
        LibraryFilter(LibraryScope.valueOf(scope!!), LibrarySort.valueOf(sort!!), genre, name.orEmpty())
    },
)

/** Where a remote's focus goes when a filter leaves nothing to show. */
internal const val FilterEntryKey = "filter.Sort"

private enum class Opened { Categories, Name }

/** What a library page can be narrowed to and ordered by, on one line. */
@Composable
internal fun LibraryFilterBar(kind: LibraryKind, filter: LibraryFilter, api: KobblerApi, accent: Color, onFilter: (LibraryFilter) -> Unit) {
    var opened by remember { mutableStateOf<Opened?>(null) }
    val close = { opened = null }
    val sorts = kind.sorts.filter { api.canWant || !it.manage }
    FilterChipRow {
        if (kind.scopes.size > 1) {
            SegmentedFilter(
                options = kind.scopes.map { it.label },
                selectedIndex = kind.scopes.indexOf(filter.scope),
                onSelected = { onFilter(filter.copy(scope = kind.scopes[it])) },
            )
        }
        if (kind.hasGenres) {
            ToolbarButton("Categories", filter.genre ?: "Categories", filter.genre != null, { opened = Opened.Categories }, end = Lucide.ChevronDown)
        }
        ChoiceButton(
            FilterField.Pick("Sort", kind.label(filter.sort), filter.sort != LibrarySort.Title, sorts.map { Choice(kind.label(it), filter.copy(sort = it)) }),
            filter, onFilter,
        )
        ToolbarButton("Name", filter.name.ifEmpty { "Find by name" }, filter.name.isNotEmpty(), { opened = Opened.Name }, start = Lucide.Search)
    }
    val pick = { picked: LibraryFilter ->
        close()
        onFilter(picked)
    }
    when (opened) {
        Opened.Categories -> BrowseCategoryPage(
            cacheKey = "genres-${kind.name}",
            loadGenres = {
                when (kind) {
                    LibraryKind.Movies -> api.getMovieGenres()
                    LibraryKind.Shows, LibraryKind.Sports -> api.getShowGenres()
                    LibraryKind.Books, LibraryKind.Audiobooks -> api.getBookGenres(kind)
                }
            },
            selected = filter.genre,
            accent = accent,
            onDismiss = close,
            onPick = { pick(filter.copy(genre = it)) },
        )
        Opened.Name -> TypedDialog(
            FilterField.Typed("Find by name", filter.name.ifEmpty { null }, "Part of a title") { filter.copy(name = it.trim()) },
            close, pick,
        )
        null -> Unit
    }
}
