package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.PillRadius
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.player.PlayOnButton
import dev.kobbler.app.ui.player.playOnOffered

internal val TopBarHeight = 64.dp

/** Never a solid strip: the controls float over the page and carry their own backing. */
@Composable
fun KobTopBar(
    modifier: Modifier = Modifier,
    isFullscreen: Boolean = false,
    onSearchClick: () -> Unit = {},
    onToggleFullscreen: (() -> Unit)? = null,
    account: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(TopBarHeight).padding(horizontal = KobappTheme.dimens.pageGutter),
    ) {
        Box(Modifier.weight(1f)) { SearchField(onSearchClick) }
        TopBarControls(isFullscreen, onToggleFullscreen, account)
    }
}

/** What stands in the page's top corner. On a title's own page, whose back button has the other corner, it is all there is. */
@Composable
internal fun TopBarControls(isFullscreen: Boolean, onToggleFullscreen: (() -> Unit)?, account: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    Row(
        // Right from the last control otherwise wanders off to whatever lies furthest right on
        // the page below, a browse grid's alphabet bar.
        modifier.focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayOnButton(Modifier.size(KobappTheme.dimens.buttonHeight).background(colors.bg.copy(alpha = 0.55f), CircleShape).border(1.dp, colors.textHi.copy(alpha = 0.22f), CircleShape).tvAutoGlow(PillRadius, TvFocusScale.None), colors.textHi)
        if (onToggleFullscreen != null) {
            KobButton(onToggleFullscreen, size = KobButtonSize.Round) {
                Icon(
                    if (isFullscreen) Lucide.Minimize else Lucide.Maximize,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        account?.invoke()
    }
}

/** How much of the corner [TopBarControls] takes, for a page's own first line to stay clear of. */
@Composable
internal fun topBarControlsWidth(fullscreen: Boolean): Dp {
    val button = KobappTheme.dimens.buttonHeight + 8.dp
    return button * (1 + (if (fullscreen) 1 else 0) + (if (playOnOffered()) 1 else 0))
}

@Composable
private fun SearchField(onClick: () -> Unit) {
    val colors = KobappTheme.colors
    val pill = KobappTheme.shapes.pill
    val key = RoundedCornerShape(6.dp)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(max = 414.dp)
            .fillMaxWidth()
            .height(44.dp)
            .tvAutoGlow(cornerRadiusDp = PillRadius, scale = TvFocusScale.None)
            .clip(pill)
            .background(colors.bg.copy(alpha = 0.88f))
            .border(1.dp, colors.textHi.copy(alpha = if (hovered) 0.3f else 0.16f), pill)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(hover, indication = null, onClick = onClick)
            .padding(start = 18.dp, end = 8.dp),
    ) {
        Icon(Lucide.Search, "Search", tint = colors.textMd, modifier = Modifier.size(18.dp))
        Text("Search kobbler", color = colors.textMd, style = KobappTheme.type.body, modifier = Modifier.weight(1f))
        Box(Modifier.border(1.dp, colors.line, key).padding(horizontal = 7.dp, vertical = 3.dp)) {
            Text("Ctrl K", color = colors.textLo, style = KobappTheme.type.caption)
        }
    }
}
