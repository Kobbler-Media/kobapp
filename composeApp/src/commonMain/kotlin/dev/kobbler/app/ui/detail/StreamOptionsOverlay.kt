package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.EmptyState
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.app.ui.player.CHOOSE_STREAM
import dev.kobbler.app.ui.player.PanelLabel
import dev.kobbler.app.ui.player.PanelLoading
import dev.kobbler.app.ui.player.PanelTitleRow
import dev.kobbler.app.ui.player.SidePanel
import dev.kobbler.app.ui.player.needsDownloading
import dev.kobbler.app.ui.player.playerColors
import dev.kobbler.app.ui.player.sidePanelFade
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobplayer.ui.KeyHint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The releases of a title, over what is playing or over its page. The flag only marks a row: what
 * was marked goes out through [onReports] once the panel is gone, so a slip can be taken back.
 */
@Composable
fun StreamOptionsOverlay(
    options: List<StreamOption>,
    errors: List<String>,
    loading: Boolean,
    onSelect: (StreamOption) -> Unit,
    onDismiss: () -> Unit,
    playing: StreamOption? = null,
    /** One was chosen already: playing, or given up on. */
    another: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    onReports: ((List<StreamReport>) -> Unit)? = null,
) {
    val formFactor = LocalFormFactor.current
    val phone = formFactor == FormFactor.Phone
    val marks = remember { StreamMarks() }
    val sent by rememberUpdatedState(onReports)
    DisposableEffect(marks) { onDispose { marks.reports().takeIf { it.isNotEmpty() }?.let { sent?.invoke(it) } } }
    val close = {
        val instead = options.takeOverFrom(playing, marks)
        if (instead != null) onSelect(instead) else onDismiss()
    }
    InterceptBack(enabled = true, onBack = close)

    val listings = remember(options, playing) { options.foldCopies(playing) }
    val focus = remember { FocusRequester() }
    // A touch screen draws focus as a ring, which on a phone reads as a selection.
    val ready = !loading && options.isNotEmpty()
    LaunchedEffect(ready) {
        if (ready && !phone) {
            delay(100)
            runCatching { focus.requestFocus() }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(KobappTheme.colors.bg.copy(alpha = 0.55f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        val upright = maxWidth < 600.dp
        val width = if (upright) maxWidth else when (formFactor) {
            FormFactor.Phone -> maxWidth * 0.82f
            FormFactor.TV -> maxWidth * 0.66f
            FormFactor.Desktop -> (maxWidth * 0.62f).coerceAtMost(860.dp)
        }
        if (title != null && maxWidth - width > 200.dp) PickerTitle(title, subtitle, formFactor, onReports != null, Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 30.dp).width(maxWidth - width - 36.dp))
        SidePanel("streamOptions", formFactor, width, close, closeLabel = "Close streams", closeAtEnd = true, fade = if (upright) 0.dp else sidePanelFade(formFactor)) {
            PanelTitleRow(if (another) CHOOSE_STREAM else ChooseStreamLabel)
            countLine(listings.map { it.option }, loading)?.let { Text(it, style = KobappTheme.type.caption, color = KobappTheme.colors.textLo, modifier = Modifier.padding(start = 4.dp)) }
            errors.forEach { Text(it, style = KobappTheme.type.bodySm, color = KobappTheme.colors.err, modifier = Modifier.padding(start = 4.dp, top = 2.dp)) }
            when {
                loading -> PanelLoading()
                options.isEmpty() -> EmptyState(icon = Lucide.CloudOff, title = "No streams found")
                else -> StreamList(listings, playing, marks, phone, focus, onSelect, marks::flip.takeIf { onReports != null })
            }
        }
    }
}

@Composable
private fun ColumnScope.StreamList(
    listings: List<StreamListing>,
    playing: StreamOption?,
    marks: StreamMarks,
    phone: Boolean,
    entry: FocusRequester,
    onSelect: (StreamOption) -> Unit,
    onFlag: ((StreamOption) -> Unit)?,
) {
    val options = listings.map { it.option }
    val copies = listings.associate { it.option.id to it.copies }
    val opensOn = (options.firstOrNull { it.sameCopyAs(playing) } ?: options.first()).id
    val sections = streamSections(options)
    // Focus needs the row composed, and the one playing can be far down the list.
    val state = rememberLazyListState(remember { rowOf(opensOn, sections).let { if (it <= 1) 0 else it } })
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(top = 4.dp, bottom = if (phone) 72.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) {
        sections.forEach { section ->
            section.title?.let { item(key = "section.$it") { PanelLabel(it) } }
            items(section.options, key = { it.id }) { option ->
                StreamOptionRow(
                    option = option,
                    copies = copies.getValue(option.id),
                    onSelect = { onSelect(option) },
                    playing = option.sameCopyAs(playing),
                    marked = marks.isBad(option),
                    onFlag = onFlag?.let { { it(option) } },
                    modifier = Modifier.focusKey("option.${option.id}").then(if (option.id == opensOn) Modifier.focusRequester(entry) else Modifier),
                )
            }
        }
    }
}

private fun rowOf(id: String, sections: List<StreamSection>): Int {
    var row = 0
    for (section in sections) {
        if (section.title != null) row++
        val at = section.options.indexOfFirst { it.id == id }
        if (at >= 0) return row + at
        row += section.options.size
    }
    return 0
}

@Composable
private fun PickerTitle(title: String, subtitle: String?, formFactor: FormFactor, marks: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis)
        subtitle?.let { Text(it, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (formFactor != FormFactor.TV) return@Column
        val colors = playerColors()
        KeyHint("OK", "Choose", colors)
        if (marks) KeyHint("Right", "Mark as bad", colors)
        KeyHint("Back", "Close", colors)
    }
}

private fun countLine(options: List<StreamOption>, loading: Boolean): String? {
    if (loading || options.isEmpty()) return null
    return listOfNotNull(
        if (options.size == 1) "1 stream" else "${options.size} streams",
        "${options.count { !it.needsDownloading }} ready",
        options.first().debridProvider.takeIf { it.isNotBlank() }?.let(::debridServiceName),
    ).joinToString(", ")
}
