package dev.kobbler.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.kobfocus.FocusScope
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey

internal const val OptionsModalTag = "options-modal"

/**
 * A list of [OptionItem]s for the control at [anchor]: a popup beside it, and on a TV a modal in the
 * middle of the screen headed by [title]. Closing hands focus back to [anchor].
 */
@Composable
internal fun OptionsMenu(
    expanded: Boolean,
    title: String,
    anchor: FocusRequester,
    onClose: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val entry = remember(expanded) { OptionsEntry() }
    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        repeat(10) {
            // The items attach a frame or more after the menu opens, and a requester with
            // nothing attached yet neither throws nor focuses: only the result says it took.
            if (entry.request()) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    val close = {
        onClose()
        runCatching { anchor.requestFocus() }
        Unit
    }
    val items: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalOptionsEntry provides entry) { content(close) }
    }
    if (LocalFormFactor.current == FormFactor.TV) {
        if (expanded) OptionsModal(title, close, items)
    } else {
        OptionsPopup(expanded, close, items)
    }
}

@Composable
private fun OptionsModal(title: String, onClose: () -> Unit, items: @Composable ColumnScope.() -> Unit) {
    val colors = KobappTheme.colors
    val shape = RoundedCornerShape(16.dp)
    // Its own memory: the page's must still name the control this was opened from.
    val focusScope = remember { FocusScope() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalFocusScope provides focusScope) {
            Column(
                Modifier
                    .testTag(OptionsModalTag)
                    .dialogKeys(onClose)
                    .width(340.dp)
                    .heightIn(max = 460.dp)
                    .clip(shape)
                    .background(colors.elev1)
                    .border(1.dp, colors.lineSoft, shape)
                    .padding(vertical = 14.dp),
            ) {
                Text(
                    title,
                    style = KobappTheme.type.h3,
                    color = colors.textHi,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 10.dp),
                )
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp), content = items)
            }
        }
    }
}

@Composable
private fun OptionsPopup(expanded: Boolean, onClose: () -> Unit, items: @Composable ColumnScope.() -> Unit) {
    val colors = KobappTheme.colors
    val heldConfirm = remember(expanded) { HeldConfirmSwallower(expanded && ConfirmKeyHold.held) }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onClose,
        modifier = Modifier.onPreviewKeyEvent(heldConfirm::onPreviewKey).widthIn(min = 220.dp, max = 340.dp),
        shape = RoundedCornerShape(14.dp),
        containerColor = colors.elev1,
        // Material's own surface treatment shows through as a pale outline behind the
        // panel on this theme; the app draws its own edges.
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, colors.lineSoft),
        content = items,
    )
}

/** The menu is its own window, where nothing holds focus until asked: the option in force, or else the first. */
private class OptionsEntry {
    private val first = FocusRequester()
    private val chosen = FocusRequester()
    private var firstTaken = false
    private var chosenTaken = false

    fun claim(selected: Boolean): FocusRequester? = when {
        selected && !chosenTaken -> chosen.also { chosenTaken = true }
        !firstTaken -> first.also { firstTaken = true }
        else -> null
    }

    fun request(): Boolean = (chosenTaken && take(chosen)) || (firstTaken && take(first))

    private fun take(requester: FocusRequester) = runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
}

private val LocalOptionsEntry = compositionLocalOf<OptionsEntry?> { null }

/** [icon] may be left out where no option of the list has one. */
@Composable
internal fun OptionItem(
    key: String,
    icon: ImageVector?,
    label: String,
    accent: Color = KobappTheme.colors.action,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = KobappTheme.colors
    val marked = !enabled || selected
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    // A filled row rather than the ring the rest of the app uses: the ring is drawn
    // outside the element's bounds and a menu row has none to spare — it escaped the
    // panel as a stray white outline.
    var focused by remember { mutableStateOf(false) }
    val lit = focused && focusDecorated()
    val entry = LocalOptionsEntry.current
    val requester = remember { entry?.claim(selected) }
    val tv = LocalFormFactor.current == FormFactor.TV
    val fill = when {
        lit && tv -> colors.elev3
        lit || (hovered && enabled) -> colors.elev2
        else -> Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .focusKey("action.more.$key")
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .fillMaxWidth()
            .clip(KobappTheme.shapes.card)
            .background(fill)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .clickable(hover, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = KobappTheme.dimens.buttonHeight)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        val tint = if (danger) colors.err else if (marked) accent else null
        if (icon != null) Icon(icon, null, tint = tint ?: colors.textMd, modifier = Modifier.size(18.dp))
        Text(
            label,
            style = KobappTheme.type.body,
            color = tint ?: colors.textHi,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
        if (selected) Icon(Lucide.Check, "Selected", tint = accent, modifier = Modifier.size(18.dp))
    }
}

/** What the options are about, in passing. */
@Composable
internal fun OptionsNote(text: String) = Text(
    text,
    style = KobappTheme.type.caption,
    color = KobappTheme.colors.textLo,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.widthIn(max = 340.dp).padding(horizontal = 18.dp, vertical = 6.dp),
)

@Composable
internal fun OptionsDivider() = Box(
    Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(KobappTheme.colors.lineSoft),
)
