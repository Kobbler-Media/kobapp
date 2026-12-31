package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey

private const val More = "More filters"

@Composable
internal fun DiscoverListFilters(browse: DiscoverListBrowse, api: KobblerApi, accent: Color, onAddToHome: (() -> Unit)?) {
    val filter = browse.filter
    var open by remember { mutableStateOf<String?>(null) }
    var throughMore by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<String?>(null) }
    val common = remember(filter, browse.choices) { commonFields(filter, browse.choices) }
    val more = remember(filter, browse.choices, browse.names) { moreFields(filter, browse.choices) { what, id -> browse.names[what to id] } }
    val phone = LocalFormFactor.current == FormFactor.Phone
    val chip: @Composable (String, String, Boolean, () -> Unit) -> Unit = { key, label, narrowed, onClick ->
        KobChip(
            text = label,
            style = if (narrowed) KobChipStyle.AccentTint else KobChipStyle.Default,
            accent = accent,
            modifier = (if (phone) Modifier.minimumInteractiveComponentSize() else Modifier)
                .focusKey("filter.$key", entryEligible = false),
            onClick = onClick,
        )
    }
    val shown: @Composable () -> Unit = {
        // A field from behind "More filters" stands with the rest while it narrows the list.
        (common + more.filter { it.narrowed }).forEach { field ->
            chip(field.title, field.value, field.narrowed) {
                throughMore = false
                open = field.title
            }
        }
        chip(More, More, false) {
            last = null
            open = More
        }
        if (onAddToHome != null) chip("home", "Add to Home", false, onAddToHome)
    }
    val spacing = Arrangement.spacedBy(8.dp)
    if (phone) {
        val gutter = KobappTheme.dimens.pageGutterPhone
        Row(
            Modifier.runPastEnd(gutter).horizontalScroll(rememberScrollState()).padding(end = gutter),
            horizontalArrangement = spacing,
        ) { shown() }
    } else {
        FlowRow(horizontalArrangement = spacing, verticalArrangement = spacing) { shown() }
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

/** Scrolls out to the screen's edge, over the page's gutter, instead of stopping short of it. */
private fun Modifier.runPastEnd(gutter: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.offset(horizontal = gutter.roundToPx()))
    layout(constraints.constrainWidth(placeable.width - gutter.roundToPx()), placeable.height) { placeable.placeRelative(0, 0) }
}
