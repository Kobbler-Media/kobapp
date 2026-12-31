package dev.kobbler.app.ui.detail

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.clickable
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.components.TvFocusScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.kobplayer.ui.HoverLabel
import androidx.compose.foundation.background
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle

private const val PillRadius = 24f

/**
 * The one action anyone opened the page for. How far in you are rides inside it, so
 * Resume needs no second line and no free-floating bar beneath the row.
 */
@Composable
internal fun PrimaryAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    detail: String? = null,
    progress: Float? = null,
    remaining: String? = null,
    /** The same size with progress or without: the time left then stands under the label. */
    reserveProgress: Boolean = false,
    progressModifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val fg = if (enabled) colors.bg else colors.textMd
    // Off, it is quiet rather than disabled: a remote still has to be able to stand on it.
    KobButton(
        onClick = { if (enabled) onClick() },
        style = if (enabled) KobButtonStyle.Accent else KobButtonStyle.Default,
        accent = colors.action,
        cornerRadiusDp = PillRadius,
        modifier = if (enabled) modifier else modifier.semantics { disabled() },
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        val hasProgress = progress != null || remaining != null
        Box(if (reserveProgress) Modifier.fillMaxWidth() else Modifier, contentAlignment = Alignment.CenterStart) {
            // Reserved, an invisible two-line copy sizes the button so Play matches Resume
            // while its single line sits centred instead of riding above an empty one.
            if (reserveProgress && !hasProgress) {
                ActionLines(label, detail, 0f, " ", true, fg, Modifier.alpha(0f).clearAndSetSemantics { })
            }
            ActionLines(label, detail, progress, remaining, reserveProgress, fg, progressModifier = progressModifier)
        }
    }
}

@Composable
private fun ActionLines(
    label: String,
    detail: String?,
    progress: Float?,
    remaining: String?,
    remainingBelow: Boolean,
    fg: Color,
    modifier: Modifier = Modifier,
    progressModifier: Modifier = Modifier,
) {
    Column(modifier.width(IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold)
            Text(label, style = style, color = fg, maxLines = 1)
            if (detail != null) Text(detail, style = style, color = fg, maxLines = 1)
            if (remaining != null && !remainingBelow) {
                Text("·", style = style, color = fg, modifier = Modifier.clearAndSetSemantics { })
                Text(remaining, style = style, color = fg, maxLines = 1)
            }
        }
        if (progress != null || (remaining != null && remainingBelow)) {
            Row(
                progressModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (progress != null) {
                    Box(
                        Modifier
                            .weight(1f)
                            .widthIn(min = 56.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(fg.copy(alpha = 0.3f)),
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(fg))
                    }
                }
                if (remaining != null && remainingBelow) {
                    Text(remaining, style = KobappTheme.type.caption, color = fg.copy(alpha = 0.72f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun LabelledAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    tint: Color = KobappTheme.colors.textHi,
    enabled: Boolean = true,
    caption: String = label,
    selected: Boolean = false,
    prominent: Boolean = false,
) {
    if (LocalActionsUnderLead.current) {
        CaptionedAction(icon, label, caption, onClick, modifier.semantics { this.selected = selected }, tint, enabled, prominent)
        return
    }
    val colors = KobappTheme.colors
    KobButton(
        onClick = onClick,
        style = if (prominent) KobButtonStyle.Accent else KobButtonStyle.Default,
        accent = if (prominent) colors.action else accent,
        enabled = enabled,
        cornerRadiusDp = PillRadius,
        modifier = modifier.semantics { contentDescription = label; this.selected = selected },
    ) {
        Icon(icon, null, tint = if (prominent) colors.bg else tint, modifier = Modifier.size(20.dp))
        // The button carries the name; read twice, it would also count twice for anything matching by text.
        Text(
            label,
            style = if (prominent) KobappTheme.type.body.copy(fontWeight = FontWeight.Bold) else KobappTheme.type.body,
            color = if (prominent) colors.bg else colors.textHi,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** Set for the actions that stand under a phone page's full-width lead. */
internal val LocalActionsUnderLead = compositionLocalOf { false }

@Composable
private fun CaptionedAction(
    icon: ImageVector, label: String, caption: String, onClick: () -> Unit, modifier: Modifier, tint: Color, enabled: Boolean, prominent: Boolean,
) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    Column(
        modifier
            .fillMaxWidth()
            .tvFocusGlow(focus, cornerRadiusDp = 10f, scale = TvFocusScale.Subtle)
            .clip(KobappTheme.shapes.card)
            .onFocusChanged { focus.isFocused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            // Drawn behind the icon without taking room, so its caption stays in line with the others.
            Modifier.drawBehind {
                if (!prominent) return@drawBehind
                val pill = Size(52.dp.toPx(), 32.dp.toPx())
                drawRoundRect(
                    colors.action,
                    topLeft = Offset((size.width - pill.width) / 2, (size.height - pill.height) / 2),
                    size = pill,
                    cornerRadius = CornerRadius(pill.height / 2),
                )
            },
        ) {
            Icon(
                icon, null, modifier = Modifier.size(22.dp),
                tint = if (prominent) colors.bg else if (enabled) tint else colors.textXlo,
            )
        }
        Text(
            caption,
            style = KobappTheme.type.small.copy(fontWeight = FontWeight.SemiBold),
            color = if (prominent) colors.textHi else colors.textMd,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/**
 * A secondary action as a round icon, named by a caption that floats beneath it while it
 * is focused or hovered. Labelled in place, four of these pushed Resume's row onto a
 * second line; opening out on focus re-flowed the row on every keypress; unlabelled, a
 * remote user is left guessing at glyphs. The caption takes no layout space, so focus
 * moves nothing. Touch has neither state, so on a phone a hold names it instead.
 */
@Composable
internal fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    tint: Color = KobappTheme.colors.textHi,
    style: KobButtonStyle = KobButtonStyle.Default,
    captioned: Boolean = true,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val phone = LocalFormFactor.current == FormFactor.Phone
    val showCaption = captioned && !phone && ((focused && focusDecorated()) || hovered)
    val captionAlpha by animateFloatAsState(if (showCaption) 1f else 0f)
    HoverLabel(label, enabled = captioned && phone) {
        Layout(
            content = {
                KobButton(
                    onClick = onClick,
                    style = style,
                    accent = accent,
                    enabled = enabled,
                    cornerRadiusDp = PillRadius,
                    modifier = modifier
                        .onFocusChanged { focused = it.isFocused }
                        .hoverable(hover)
                        .semantics { contentDescription = label },
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                }
                if (captioned) {
                    Text(
                        label,
                        style = KobappTheme.type.bodySm,
                        color = KobappTheme.colors.textMd,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = captionAlpha }.clearAndSetSemantics { },
                    )
                }
            },
        ) { measurables, constraints ->
            val button = measurables[0].measure(constraints)
            val caption = measurables.getOrNull(1)?.measure(Constraints())
            val gap = CaptionGap.roundToPx()
            layout(button.width, button.height) {
                button.place(0, 0)
                caption?.place((button.width - caption.width) / 2, button.height + gap)
            }
        }
    }
}

private val CaptionGap = 8.dp
