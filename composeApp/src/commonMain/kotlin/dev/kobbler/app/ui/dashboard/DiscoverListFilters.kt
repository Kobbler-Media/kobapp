package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.KobblerApi

private const val More = "More filters"

@Composable
internal fun DiscoverListFilters(browse: DiscoverListBrowse, api: KobblerApi, accent: Color, onAddToHome: (() -> Unit)?) {
    val filter = browse.filter
    var open by remember { mutableStateOf<String?>(null) }
    var throughMore by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<String?>(null) }
    val common = remember(filter, browse.choices) { commonFields(filter, browse.choices) }
    val more = remember(filter, browse.choices, browse.names) { moreFields(filter, browse.choices) { what, id -> browse.names[what to id] } }
    FilterChipRow {
        // A field from behind "More filters" stands with the rest while it narrows the list.
        (common + more.filter { it.narrowed }).forEach { field ->
            FilterChip(field.title, field.value, field.narrowed, accent) {
                throughMore = false
                open = field.title
            }
        }
        FilterChip(More, More, false, accent) {
            last = null
            open = More
        }
        if (onAddToHome != null) FilterChip("home", "Add to Home", false, accent, onAddToHome)
    }
    if (open == More) {
        MoreFiltersDialog(more, accent, last, onOpen = { throughMore = true; last = it.title; open = it.title }, onDismiss = { open = null })
        return
    }
    (common + more).firstOrNull { it.title == open }?.let { field ->
        val close = { open = if (throughMore) More else null }
        FilterFieldDialog(field, filter, browse, api, accent, onDismiss = close) { picked, done ->
            if (done) close()
            browse.narrow(picked)
        }
    }
}
