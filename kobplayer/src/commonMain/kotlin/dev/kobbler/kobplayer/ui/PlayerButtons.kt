package dev.kobbler.kobplayer.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.kobfocus.LocalFocusVisibility

/** Sizes of the button row. A TV is drawn at 960dp across, so its figures are smaller and read from further off. */
class RowSize(val height: Dp, val icon: Dp, val pad: Dp, val gap: Dp, val between: Dp, val open: Dp, val text: TextStyle)

@Composable
fun rowSize(chrome: PlayerChrome): RowSize {
    val base = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    return remember(chrome, base) {
        when (chrome) {
            PlayerChrome.Touch -> RowSize(48.dp, 20.dp, 13.dp, 8.dp, 6.dp, 0.dp, base.copy(fontSize = 14.sp))
            PlayerChrome.Pointer -> RowSize(44.dp, 20.dp, 16.dp, 9.dp, 6.dp, 204.dp, base.copy(fontSize = 15.sp))
            PlayerChrome.Tv -> RowSize(38.dp, 18.dp, 15.dp, 8.dp, 5.dp, 184.dp, base.copy(fontSize = 13.5.sp))
        }
    }
}

/** Lit when a remote or keyboard is on it, or a mouse is over it. */
class Lit(val source: MutableInteractionSource, val focused: Boolean, val hovered: Boolean, internal val hasFocus: Boolean) {
    val on get() = focused || hovered
}

@Composable
fun rememberLit(): Lit {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    return Lit(source, focused && LocalFocusVisibility.current.visible, hovered, focused)
}

/** Turned off while a remote is on it, a button keeps focus until the remote moves away: Compose would drop it to nowhere. */
fun Modifier.press(lit: Lit, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    clickable(interactionSource = lit.source, indication = null, enabled = enabled || lit.hasFocus, role = role) { if (enabled) onClick() }
        .then(if (enabled) Modifier else Modifier.semantics { disabled() })

@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    colors: PlayerColors,
    size: RowSize,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    word: String = label,
    enabled: Boolean = true,
    chosen: Boolean = false,
    tint: Color? = null,
    fill: Color = colors.soft,
    after: String? = null,
    /** The longest [word] gets, when it changes in place: the button keeps room for it. */
    widestWord: String? = null,
    /** Read out by [label] alone, for a button whose word may be shorter or gone. */
    described: Boolean = true,
) {
    val lit = rememberLit()
    val white = chosen || lit.focused
    val content = if (white || fill == colors.accent) colors.onPrimary else colors.primary
    Row(
        modifier
            .height(size.height)
            .alpha(if (enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(50))
            .background(if (white) colors.primary else if (lit.hovered) colors.primary.copy(alpha = 0.22f) else fill)
            .press(lit, enabled, onClick = onClick)
            .then(if (described) Modifier.semantics { contentDescription = label } else Modifier)
            .padding(horizontal = size.pad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(size.gap),
    ) {
        if (icon != null) Icon(icon, null, tint = tint ?: content, modifier = Modifier.size(size.icon))
        val room = widestWord?.let { with(LocalDensity.current) { rememberTextMeasurer().measure(it, size.text, maxLines = 1).size.width.toDp() } } ?: 0.dp
        Text(word, style = size.text, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(min = room).then(if (described) Modifier.clearAndSetSemantics {} else Modifier))
        if (after != null) Text(after, style = size.text.copy(fontWeight = FontWeight.Medium), color = content.copy(alpha = 0.65f), maxLines = 1)
    }
}

@Composable
fun RoundButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    colors: PlayerColors,
    diameter: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    chosen: Boolean = false,
    tint: Color? = null,
    fill: Color = Color.Transparent,
    named: Boolean = false,
) {
    val lit = rememberLit()
    val white = chosen || lit.focused
    HoverLabel(label, modifier, enabled = named) {
        Box(
            Modifier
                .size(diameter)
                .alpha(if (enabled) 1f else 0.35f)
                .clip(CircleShape)
                .background(if (white) colors.primary else if (lit.hovered) colors.soft else fill)
                .press(lit, enabled, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (white) colors.onPrimary else tint ?: colors.primary, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
internal fun PlayButton(isPlaying: Boolean, colors: PlayerColors, diameter: Dp, modifier: Modifier, onClick: () -> Unit) {
    val lit = rememberLit()
    Box(
        modifier
            .size(diameter)
            .clip(CircleShape)
            .background(if (lit.focused) colors.accent else colors.primary)
            .press(lit, onClick = onClick)
            .swipesAreNoTaps()
            .semantics { contentDescription = "Play/Pause" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            null, tint = colors.onPrimary, modifier = Modifier.size(diameter * 0.54f),
        )
    }
}

/**
 * An icon that opens to its word while it is lit. One in a row is always open and every open one
 * is as wide as the next, so moving a step changes two buttons and shifts nothing else.
 */
@Composable
private fun GrowingButton(action: PlayerAction, open: Boolean, chosen: Boolean, onLit: () -> Unit, colors: PlayerColors, size: RowSize, modifier: Modifier) {
    val lit = rememberLit()
    LaunchedEffect(lit.on) { if (lit.on) onLit() }
    val white = chosen || lit.focused
    val content = if (white) colors.onPrimary else colors.primary
    Row(
        modifier
            .height(size.height)
            .animateContentSize(tween(140))
            .width(if (open) size.open else size.height + 4.dp)
            .alpha(if (action.enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(50))
            .background(if (white) colors.primary else if (open) colors.soft else Color.Transparent)
            .press(lit, action.enabled, onClick = action.onClick)
            .semantics { contentDescription = action.label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(size.height + 4.dp, size.height), contentAlignment = Alignment.Center) {
            Icon(action.icon, null, tint = action.tint ?: content, modifier = Modifier.size(size.icon))
        }
        if (open) Text(action.word, style = size.text, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp).clearAndSetSemantics {})
    }
}

/** Which buttons carry their word while the row has room for words. */
internal fun PlayerAction.hasWord(chrome: PlayerChrome): Boolean = when (chrome) {
    PlayerChrome.Tv -> true
    PlayerChrome.Touch -> wordOnPhone
    PlayerChrome.Pointer -> !trailing
}

/**
 * [lead] at the left, then the actions. Their words show while they all fit; when they do not, the
 * whole row turns to icons rather than some of it.
 */
@Composable
internal fun ControlRow(
    actions: List<PlayerAction>,
    chosen: String?,
    chrome: PlayerChrome,
    colors: PlayerColors,
    buttonModifier: @Composable (key: String) -> Modifier,
    modifier: Modifier = Modifier,
    leftAligned: Boolean = false,
    end: @Composable RowScope.() -> Unit = {},
    lead: @Composable RowScope.() -> Unit,
) {
    val size = rowSize(chrome)
    val measurer = rememberTextMeasurer()
    val words = remember(actions.map { it.word }, chrome) {
        actions.filter { it.hasWord(chrome) }.sumOf { measurer.measure(it.word, size.text, maxLines = 1).size.width }
    }
    var open by remember { mutableStateOf(PlayerMenu.Sound.key) }
    SubcomposeLayout(modifier) { constraints ->
        val loose = Constraints(maxHeight = constraints.maxHeight)
        val leading = subcompose("lead") { Row(verticalAlignment = Alignment.CenterVertically, content = lead) }.single().measure(loose)
        val ending = subcompose("end") { Row(verticalAlignment = Alignment.CenterVertically, content = end) }.single().measure(loose)
        val worded = actions.count { it.hasWord(chrome) }
        val iconOnly = actions.size - worded
        val needed = words + worded * (size.icon + size.gap + size.pad * 2).roundToPx() +
            iconOnly * size.height.roundToPx() + actions.size * size.between.roundToPx()
        val room = constraints.maxWidth - leading.width - ending.width
        val fits = needed <= room
        val row = subcompose(if (fits) "words" else "icons") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (fits || chrome == PlayerChrome.Touch) size.between else 0.dp)) {
                val opened = open.takeIf { key -> actions.any { it.key == key } } ?: actions.firstOrNull()?.key
                for (action in actions) {
                    val button = buttonModifier(action.key)
                    val isChosen = chosen == action.key
                    when {
                        fits && action.hasWord(chrome) -> PillButton(
                            action.label, action.onClick, colors, size, button, action.icon, action.word, action.enabled, isChosen, action.tint,
                        )
                        fits || chrome == PlayerChrome.Touch -> RoundButton(
                            action.label, action.icon, action.onClick, colors, size.height, size.icon, button, action.enabled, isChosen, action.tint,
                            fill = if (fits) Color.Transparent else colors.soft, named = !isChosen,
                        )
                        else -> GrowingButton(action, open = action.key == opened, chosen = isChosen, onLit = { open = action.key }, colors, size, button)
                    }
                }
            }
        }.single().measure(loose.copy(maxWidth = room.coerceAtLeast(0)))
        val height = maxOf(leading.height, row.height, ending.height)
        val width = constraints.maxWidth
        layout(width, height) {
            leading.place(0, (height - leading.height) / 2)
            val rowX = if (leftAligned) leading.width else width - ending.width - row.width
            row.place(rowX, (height - row.height) / 2)
            ending.place(width - ending.width, (height - ending.height) / 2)
        }
    }
}

@Composable
internal fun RowGap(width: Dp = 4.dp) = Spacer(Modifier.width(width))
