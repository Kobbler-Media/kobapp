package dev.kobbler.app.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonIcon
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.MenuOpenShade
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobplayer.ui.HoverLabel

@Composable
internal fun LabelledAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = KobappTheme.colors.textHi,
    enabled: Boolean = true,
    caption: String = label,
    selected: Boolean = false,
    prominent: Boolean = false,
    menuOpen: Boolean = false,
) {
    if (LocalActionsUnderLead.current) {
        CaptionedAction(icon, label, caption, onClick, modifier.semantics { this.selected = selected }, tint, enabled, prominent, menuOpen)
        return
    }
    val colors = KobappTheme.colors
    KobButton(
        onClick = onClick,
        style = if (prominent) KobButtonStyle.Primary else KobButtonStyle.Ghost,
        size = KobButtonSize.Big,
        enabled = enabled,
        menuOpen = menuOpen,
        modifier = modifier.semantics { contentDescription = label; this.selected = selected },
    ) {
        KobButtonIcon(icon, KobButtonSize.Big, if (prominent) colors.onAction else tint)
        // The button carries the name; read twice, it would also count twice for anything matching by text.
        Text(label, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Set for the actions that stand under a phone page's full-width lead. */
internal val LocalActionsUnderLead = compositionLocalOf { false }

@Composable
private fun CaptionedAction(
    icon: ImageVector, label: String, caption: String, onClick: () -> Unit, modifier: Modifier, tint: Color, enabled: Boolean, prominent: Boolean,
    menuOpen: Boolean,
) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    Column(
        modifier
            .fillMaxWidth()
            .tvFocusGlow(focus, cornerRadiusDp = 10f, scale = TvFocusScale.Subtle)
            .clip(KobappTheme.shapes.card)
            .then(if (menuOpen) Modifier.background(MenuOpenShade) else Modifier)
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
            maxLines = 1,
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
    modifier: Modifier = Modifier,
    tint: Color = KobappTheme.colors.textHi,
    style: KobButtonStyle = KobButtonStyle.Ghost,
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
                    size = KobButtonSize.Round,
                    enabled = enabled,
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
