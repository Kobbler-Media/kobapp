package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonIcon
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.LocalTvFocusDecor
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.PillRadius
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.components.kobFocusRing
import dev.kobbler.app.ui.components.tvFocusProgress
import dev.kobbler.kobfocus.focusKey

internal const val ChooseStreamLabel = "Choose a stream"

private val EdgeWidth = 50.dp

/**
 * The one action anyone opened the page for, as wide as its words or, with [fill], as the page.
 * [onPickStream] gives it a right edge of its own that opens the list of streams.
 */
@Composable
internal fun PrimaryAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    detail: String? = null,
    remaining: String? = null,
    fill: Boolean = false,
    onPickStream: (() -> Unit)? = null,
) {
    // Off, it is quiet rather than disabled: a remote still has to be able to stand on it.
    val press = { if (enabled) onClick() }
    val main = if (enabled) modifier else modifier.semantics { disabled() }
    val ink = if (enabled) KobappTheme.colors.onAction else KobappTheme.colors.textMd
    if (onPickStream != null) {
        SplitButton(press, onPickStream, main, enabled, ink, fill) { PrimaryWords(icon, label, detail, remaining, ink) }
        return
    }
    KobButton(
        onClick = press,
        style = if (enabled) KobButtonStyle.Primary else KobButtonStyle.Ghost,
        size = KobButtonSize.Big,
        modifier = if (fill) main.fillMaxWidth() else main,
    ) {
        PrimaryWords(icon, label, detail, remaining, ink)
    }
}

@Composable
private fun PrimaryWords(icon: ImageVector, label: String, detail: String?, remaining: String?, ink: Color) {
    KobButtonIcon(icon, KobButtonSize.Big, ink)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (detail != null) Text(detail, color = ink, maxLines = 1)
        if (remaining != null) {
            Text("·", color = ink, modifier = Modifier.clearAndSetSemantics { })
            Text(remaining, color = ink, maxLines = 1)
        }
    }
}

/** Two controls in one pill: a focusable parent would swallow a remote's press aimed at either. */
@Composable
private fun SplitButton(
    onClick: () -> Unit,
    onEdge: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    ink: Color,
    fill: Boolean,
    words: @Composable () -> Unit,
) {
    val colors = KobappTheme.colors
    val shape = KobappTheme.shapes.pill
    var mainFocused by remember { mutableStateOf(false) }
    var edgeFocused by remember { mutableStateOf(false) }
    val edgeLit = edgeFocused && focusDecorated()
    Row(
        (if (fill) Modifier.fillMaxWidth() else Modifier)
            .height(IntrinsicSize.Min)
            .kobFocusRing(tvFocusProgress(mainFocused || edgeFocused), cornerRadiusDp = PillRadius, accent = KobappTheme.accent)
            .clip(shape)
            .background(if (enabled) colors.action else colors.bg.copy(alpha = 0.55f))
            .then(if (enabled) Modifier else Modifier.border(1.dp, colors.textHi.copy(alpha = 0.22f), shape)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The ring goes around the whole pill, not around half of it as well.
        CompositionLocalProvider(LocalTvFocusDecor provides false) {
            KobButton(
                onClick = onClick,
                style = KobButtonStyle.Bare,
                size = KobButtonSize.Big,
                modifier = modifier.weight(1f, fill = fill).onFocusChanged { mainFocused = it.isFocused },
            ) {
                // As much on the left as the edge takes on the right, so the words stay in the middle of the page.
                if (fill) Spacer(Modifier.width(EdgeWidth - 8.dp))
                words()
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(ink.copy(alpha = 0.28f)))
        Box(
            Modifier
                .width(EdgeWidth - 1.dp)
                .fillMaxHeight()
                .focusKey("pickStream", entryEligible = false)
                .onFocusChanged { edgeFocused = it.isFocused }
                .background(if (edgeLit) colors.textHi else Color.Transparent)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onEdge),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.ListVideo, ChooseStreamLabel, tint = if (edgeLit) colors.bg else ink, modifier = Modifier.size(20.dp))
        }
    }
}
