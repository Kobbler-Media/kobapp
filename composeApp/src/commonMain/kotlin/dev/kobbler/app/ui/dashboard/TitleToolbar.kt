package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.shows
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonIcon
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.components.SegmentedFilter
import dev.kobbler.kobfocus.focusKey

// What the row takes with everything in it, near enough.
private val KindsWidth = 250.dp
private val ChoiceWidth = 125.dp
private val MoreWidth = 150.dp

/** Films, shows or both, and what else narrows a list: in the open where it fits on one line, else behind one button. */
@Composable
internal fun TitleToolbar(browse: TitleBrowse, api: KobblerApi, menu: List<MenuEntry>, modifier: Modifier = Modifier) {
    val filter = browse.filter
    val common = remember(filter, browse.choices) { commonFields(filter, browse.choices) }
    val more = remember(filter, browse.choices) { moreFields(filter, browse.choices) }
    var room by remember { mutableStateOf(Dp.Infinity) }
    val density = LocalDensity.current
    val compact = LocalFormFactor.current == FormFactor.Phone || room < KindsWidth + ChoiceWidth * common.size + MoreWidth
    Box(modifier.fillMaxWidth().onSizeChanged { room = with(density) { it.width.toDp() } }) {
        if (compact) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                KindFilter(browse, menu)
                val sheet = if (common.any { it.section == "Sort by" }) "Filter and sort" else "Filters"
                SheetButton("Filters", sheet, common + more, TitleFilter(filter.list, filter.kind), browse, api, KobButtonStyle.Ghost)
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                KindFilter(browse, menu)
                common.forEach { ChoiceButton(it, filter, browse::narrow) }
                SheetButton("More filters", "More filters", more, filter.withoutMore(), browse, api, KobButtonStyle.Bare)
            }
        }
    }
}

/** Nothing where only films or only shows are on. */
@Composable
private fun KindFilter(browse: TitleBrowse, menu: List<MenuEntry>) {
    if (!menu.shows("movies") || !menu.shows("tv")) return
    SegmentedFilter(
        options = TitleKind.entries.map { it.label },
        selectedIndex = browse.filter.kind.ordinal,
        onSelected = { browse.narrow(browse.filter.copy(kind = TitleKind.entries[it])) },
    )
}

/** What a list is narrowed or ordered by, opening its choices beside it. */
@Composable
internal fun <F> ChoiceButton(
    field: FilterField.Pick<F>,
    now: F,
    onPick: (F) -> Unit,
    style: KobButtonStyle = KobButtonStyle.Bare,
    label: String = field.value,
) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    Box {
        ToolbarButton(field.title, label, field.narrowed, { open = true }, anchor, style, end = Lucide.ChevronDown, menuOpen = open)
        OptionsMenu(open, field.title, anchor, { open = false }) { close ->
            field.choices.forEach { choice ->
                OptionItem(choice.label, null, choice.label, selected = choice.filter == now, onClick = { close(); onPick(choice.filter) })
            }
        }
    }
}

@Composable
internal fun ToolbarButton(
    key: String,
    label: String,
    narrowed: Boolean,
    onClick: () -> Unit,
    anchor: FocusRequester = remember { FocusRequester() },
    style: KobButtonStyle = KobButtonStyle.Bare,
    start: ImageVector? = null,
    end: ImageVector? = null,
    menuOpen: Boolean = false,
) {
    val colors = KobappTheme.colors
    val tint = if (narrowed) colors.action else colors.textHi
    KobButton(
        onClick = onClick,
        style = style,
        size = KobButtonSize.Small,
        menuOpen = menuOpen,
        modifier = (if (LocalFormFactor.current == FormFactor.Phone) Modifier.minimumInteractiveComponentSize() else Modifier)
            .focusKey("filter.$key", focusRequester = anchor, entryEligible = false),
    ) {
        if (start != null) KobButtonIcon(start, KobButtonSize.Small, tint)
        Text(label, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end != null) KobButtonIcon(end, KobButtonSize.Small, tint)
    }
}

@Composable
private fun SheetButton(
    label: String,
    title: String,
    fields: List<FilterField<TitleFilter>>,
    cleared: TitleFilter,
    browse: TitleBrowse,
    api: KobblerApi,
    style: KobButtonStyle,
) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    val narrowing = fields.count { it.narrowed }
    ToolbarButton("more", if (narrowing > 0) "$label ($narrowing)" else label, narrowing > 0, { open = true }, anchor, style, start = Lucide.SlidersHorizontal)
    if (open) {
        FilterSheet(title, fields, cleared, browse, api) {
            open = false
            runCatching { anchor.requestFocus() }
        }
    }
}
