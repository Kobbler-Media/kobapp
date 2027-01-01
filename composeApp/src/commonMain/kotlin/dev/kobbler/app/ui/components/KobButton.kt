package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.ButtonWeight
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor

/** [Bare] has no plate until it is pointed at. */
enum class KobButtonStyle { Ghost, Primary, Danger, Bare }

/** [Big] is for a page's hero; [Round] holds an icon and nothing else. */
enum class KobButtonSize { Small, Default, Big, Round }

internal const val PillRadius = 999f

/** One instance: a new one is never equal to the last, so it lays the button out again mid-press, which can cancel the press. */
private val CentredContent = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)

internal val KobButtonSize.height: Dp
    @Composable get() = when (this) {
        KobButtonSize.Small -> KobappTheme.dimens.smallButtonHeight
        KobButtonSize.Default, KobButtonSize.Round -> KobappTheme.dimens.buttonHeight
        KobButtonSize.Big -> if (LocalFormFactor.current == FormFactor.Phone) KobappTheme.dimens.buttonHeight else KobappTheme.dimens.bigButtonHeight
    }

private val KobButtonSize.textStyle: TextStyle
    @Composable get() {
        val type = KobappTheme.type
        val tv = LocalFormFactor.current == FormFactor.TV
        val base = when (this) {
            KobButtonSize.Small -> type.bodySm
            KobButtonSize.Big -> if (LocalFormFactor.current == FormFactor.Phone) type.body.copy(fontSize = 15.sp) else type.body.copy(fontSize = if (tv) 16.sp else 17.sp)
            KobButtonSize.Default, KobButtonSize.Round -> if (tv) type.body else type.body.copy(fontSize = 15.sp)
        }
        return base.copy(fontWeight = ButtonWeight)
    }

private fun KobButtonSize.padding(tv: Boolean): Dp = when (this) {
    KobButtonSize.Small -> 14.dp
    KobButtonSize.Default -> if (tv) 18.dp else 20.dp
    KobButtonSize.Big -> if (tv) 22.dp else 24.dp
    KobButtonSize.Round -> 0.dp
}

/** What lies over a control for as long as the menu it opened is up. */
internal val MenuOpenShade: Color
    @Composable get() = KobappTheme.colors.textHi.copy(alpha = 0.26f)

/** Every button of a size is one height, whatever is in it, so a row of them lines up. */
@Composable
fun KobButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: KobButtonStyle = KobButtonStyle.Ghost,
    size: KobButtonSize = KobButtonSize.Default,
    enabled: Boolean = true,
    menuOpen: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = KobappTheme.colors
    val shape = KobappTheme.shapes.pill
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    // onFocusChanged is the authoritative signal: the interaction source only reports
    // focus the clickable itself took, and misses focus delegated in from a parent
    // focusGroup — which is how entry focus arrives on TV.
    var hasFocus by remember { mutableStateOf(false) }
    val lit = isFocused || hasFocus
    val focusProgress = tvFocusProgress(lit)
    val pointed = (hovered && enabled) || menuOpen
    val shade = if (menuOpen) MenuOpenShade else colors.textHi.copy(alpha = 0.12f)
    val fill = when (style) {
        KobButtonStyle.Ghost -> colors.bg.copy(alpha = 0.55f).let { if (pointed) shade.compositeOver(it) else it }
        KobButtonStyle.Primary -> if (pointed) lerp(colors.action, Color.White, 0.12f) else colors.action
        KobButtonStyle.Danger -> if (pointed) lerp(colors.err, Color.White, 0.12f) else colors.err
        KobButtonStyle.Bare -> if (pointed) shade else Color.Transparent
    }
    val onFill = when (style) {
        KobButtonStyle.Primary, KobButtonStyle.Danger -> colors.onAction
        KobButtonStyle.Ghost, KobButtonStyle.Bare -> colors.textHi
    }
    val strength = if (enabled) 1f else 0.5f
    val height = size.height
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (size == KobButtonSize.Round) Arrangement.Center else CentredContent,
        modifier = modifier
            .onFocusChanged { hasFocus = it.isFocused }
            // Ring drawing has to come before .clip so the stroke that sits
            // outside the button shape isn't clipped away.
            .kobFocusRing(focusProgress, cornerRadiusDp = PillRadius, accent = KobappTheme.accent)
            .clip(shape)
            .background(fill.copy(alpha = fill.alpha * strength))
            .then(if (style == KobButtonStyle.Ghost) Modifier.border(1.dp, colors.textHi.copy(alpha = (if (menuOpen) 0.7f else 0.22f) * strength), shape) else Modifier)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            // Turned off while a remote is on it, it keeps focus until the remote moves away:
            // Compose would drop it to nowhere.
            .clickable(enabled = enabled || lit, interactionSource = interaction, indication = null) { if (enabled) onClick() }
            .then(if (enabled) Modifier else Modifier.semantics { disabled() })
            .defaultMinSize(minWidth = height, minHeight = height)
            .padding(horizontal = size.padding(LocalFormFactor.current == FormFactor.TV)),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides onFill.copy(alpha = onFill.alpha * strength),
            LocalTextStyle provides size.textStyle,
        ) {
            content()
        }
    }
}

@Composable
fun KobButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: KobButtonStyle = KobButtonStyle.Ghost,
    size: KobButtonSize = KobButtonSize.Default,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    menuOpen: Boolean = false,
) {
    KobButton(onClick = onClick, modifier = modifier, style = style, size = size, enabled = enabled, menuOpen = menuOpen) {
        if (icon != null) KobButtonIcon(icon, size, iconTint)
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun KobButtonIcon(icon: ImageVector, size: KobButtonSize = KobButtonSize.Default, tint: Color = Color.Unspecified) {
    val side = when (size) {
        KobButtonSize.Small -> 16.dp
        KobButtonSize.Default -> 18.dp
        KobButtonSize.Big -> 20.dp
        KobButtonSize.Round -> 22.dp
    }
    val shown = LocalContentColor.current
    Icon(icon, null, tint = if (tint == Color.Unspecified) shown else tint.copy(alpha = tint.alpha * shown.alpha), modifier = Modifier.size(side))
}
