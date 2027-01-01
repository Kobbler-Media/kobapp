package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.NamedChoice
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.SheetWindow
import dev.kobbler.app.ui.imePaddingUnlessTv
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val TypingPauseMs = 400L

// More than this many, genres aside, and they fold into a list of their own.
private const val MostPills = 7

/** Every filter at once, gathered under headings. A choice narrows the list behind it straight away. */
@Composable
internal fun FilterSheet(
    title: String,
    fields: List<FilterField<TitleFilter>>,
    cleared: TitleFilter,
    browse: TitleBrowse,
    api: KobblerApi,
    onDismiss: () -> Unit,
) {
    val colors = KobappTheme.colors
    val side = if (LocalFormFactor.current == FormFactor.Phone) 16.dp else 20.dp
    SheetWindow(onDismiss, maxWidth = 640.dp, maxHeight = 820.dp) {
        val focusScope = LocalFocusScope.current
        val sections = fields.groupBy { it.section }.entries.sortedBy { (name) -> FilterSections.indexOf(name).let { if (it < 0) FilterSections.size else it } }
        LaunchedEffect(focusScope) { focusScope.focusFirst() }
        Column(Modifier.imePaddingUnlessTv()) {
            Row(Modifier.padding(start = side, end = side - 6.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = KobappTheme.type.h3, color = colors.textHi, modifier = Modifier.weight(1f))
                IconBtn(Lucide.X, "Close", focusKey = "filters.close", tint = colors.textMd, onClick = onDismiss)
            }
            Line(side)
            FocusEdgeSlack {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = side)) {
                    sections.forEachIndexed { i, (section, held) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.lineSoft))
                        Section(section, held, browse, api, leads = i == 0)
                    }
                }
            }
            Line(side)
            Row(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                KobButton("Clear", { browse.narrow(cleared) }, enabled = browse.filter != cleared, modifier = Modifier.focusKey("filters.clear"))
                KobButton("Show titles", onDismiss, style = KobButtonStyle.Primary, modifier = Modifier.focusKey("filters.show"))
            }
        }
    }
}

@Composable
private fun Line(side: Dp) =
    Box(Modifier.padding(horizontal = side).fillMaxWidth().height(1.dp).background(KobappTheme.colors.line))

@Composable
private fun Section(title: String, fields: List<FilterField<TitleFilter>>, browse: TitleBrowse, api: KobblerApi, leads: Boolean) {
    Column(Modifier.padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold), color = KobappTheme.colors.textHi)
        var i = 0
        while (i < fields.size) {
            val field = fields[i]
            val next = fields.getOrNull(i + 1)
            // The two ends of a range stand side by side.
            if (field is FilterField.Typed && next is FilterField.Typed) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TypedField(field, browse, Modifier.weight(1f))
                    TypedField(next, browse, Modifier.weight(1f))
                }
                i += 2
            } else {
                Named(field.title.takeIf { it != title }) { Field(field, browse, api, entry = leads && i == 0) }
                i++
            }
        }
    }
}

@Composable
private fun Named(name: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (name != null) Text(name, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd)
        content()
    }
}

@Composable
private fun Field(field: FilterField<TitleFilter>, browse: TitleBrowse, api: KobblerApi, entry: Boolean) = when (field) {
    is FilterField.Pick ->
        if (field.choices.size > MostPills && field.title != "Genre") ChoiceButton(field, browse.filter, browse::narrow, KobButtonStyle.Ghost)
        else Pills { field.choices.forEach { Pill("${field.title}.${it.label}", it.label, it.filter == browse.filter, entry = entry && it.filter == browse.filter) { browse.narrow(it.filter) } } }
    is FilterField.Several -> Pills { Toggles(field.title, field.options, field.picked) { browse.narrow(field.with(it)) } }
    is FilterField.Find -> FindField(field, browse, api)
    is FilterField.Typed -> TypedField(field, browse)
}

@Composable
private fun Pills(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(if (LocalFormFactor.current == FormFactor.Phone) 0.dp else 8.dp)) { content() }

@Composable
private fun Pill(key: String, label: String, chosen: Boolean, entry: Boolean = false, onClick: () -> Unit) = KobChip(
    text = label,
    style = if (chosen) KobChipStyle.FilterChosen else KobChipStyle.Filter,
    modifier = (if (LocalFormFactor.current == FormFactor.Phone) Modifier.minimumInteractiveComponentSize() else Modifier).focusKey("pill.$key", preferredEntry = entry),
    onClick = onClick,
)

@Composable
private fun Toggles(field: String, options: List<NamedChoice>, picked: List<Int>, onPick: (List<Int>) -> Unit) = options.forEach { option ->
    val on = option.id in picked
    Pill("$field.${option.id}", option.name, on) { onPick(if (on) picked - option.id else picked + option.id) }
}

@Composable
private fun FindField(field: FilterField.Find, browse: TitleBrowse, api: KobblerApi) {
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
    val offered = held + found.filter { it.id !in field.picked }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterText(text, field.hint, onDone = {}, key = "text.${field.title}") { text = it }
        if (nothing) Text("Nothing is called that.", style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
        if (offered.isNotEmpty()) Pills {
            Toggles(field.title, offered, field.picked) { ids ->
                browse.learn(field.what, found)
                text = ""
                browse.narrow(field.with(ids))
            }
        }
    }
}

@Composable
private fun TypedField(field: FilterField.Typed<TitleFilter>, browse: TitleBrowse, modifier: Modifier = Modifier) {
    var text by remember(field.text) { mutableStateOf(field.text.orEmpty()) }
    val current by rememberUpdatedState(field)
    val apply = { current.with(text)?.let(browse::narrow); Unit }
    LaunchedEffect(text) {
        if (text == field.text.orEmpty()) return@LaunchedEffect
        delay(TypingPauseMs)
        apply()
    }
    Named(field.title, modifier) { FilterText(text, field.hint, onDone = apply, key = "text.${field.title}", numeric = field.numeric) { text = it } }
}
