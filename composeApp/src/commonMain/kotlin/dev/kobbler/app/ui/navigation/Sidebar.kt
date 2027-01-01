package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextOverflow
import dev.kobbler.app.ui.components.Edge
import dev.kobbler.app.ui.components.edgeLine
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.kobbler.app.data.Profile
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.inMenuFace
import dev.kobbler.app.theme.wordmarkStyle
import dev.kobbler.app.resources.Res
import dev.kobbler.app.resources.brand
import dev.kobbler.app.ui.components.Lucide
import org.jetbrains.compose.resources.painterResource

data class SidebarItem(
    val section: Section,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

/** What follows the sections of the library, set apart by a line as on the web. */
private val ExtraSections = setOf(Section.Watchlist, Section.Downloads, Section.Offline, Section.Calendar, Section.Settings, Section.Activity)

/** Google's TV drawer sets 24dp icons in 48dp rows for 3 to 7 destinations; this one lists up to 14, so both are a step smaller. */
private class RailLook(val pad: Dp, val row: Dp, val icon: Dp, val logo: Dp)

private val TvRail = RailLook(pad = 8.dp, row = 40.dp, icon = 20.dp, logo = 28.dp)
private val DesktopRail = RailLook(pad = 12.dp, row = 44.dp, icon = 20.dp, logo = 34.dp)

/**
 * A fixed slot, as wide as the collapsed rail's content area, that a row's glyph is
 * centred in.
 *
 * The rail is always laid out at its expanded width and only the window onto it
 * animates, so a glyph keeps one x for the whole expand/collapse — nothing is
 * re-measured or nudged. The slot is what puts that x on the collapsed rail's centre
 * line: insetting each row by (railCentre - glyph/2) instead centres the icon's *box*
 * but not its artwork, and a material icon does not fill its own box evenly — which
 * left every section icon a few dp left of the brand mark above it.
 */
@Composable
private fun RailGlyph(width: Dp, content: @Composable () -> Unit) {
    Box(Modifier.width(width), contentAlignment = Alignment.Center) { content() }
}

@Composable
fun KobSidebar(
    items: List<SidebarItem>,
    active: Section,
    expanded: Boolean,
    tvMode: Boolean = false,
    profile: Profile? = null,
    searchSelected: Boolean = false,
    modifier: Modifier = Modifier,
    onSelect: (Section) -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
    unread: Int = 0,
    accountSelected: Boolean = false,
    onAccountClick: () -> Unit = {},
) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val collapsedWidth = if (tvMode) dimens.sidebarTv else dimens.sidebarCollapsed
    val expandedWidth = dimens.sidebarExpanded
    val look = if (tvMode) TvRail else DesktopRail
    val glyph = collapsedWidth - look.pad * 2
    val width = animateDpAsState(
        if (expanded) expandedWidth else collapsedWidth,
        animationSpec = tween(260),
    )
    // How far open the rail is, measured rather than re-animated so the labels fade
    // exactly in step with the edge that is uncovering them. Read only in layout and
    // draw: the width moves every frame of the slide.
    val reveal = remember(width, collapsedWidth, expandedWidth) {
        { ((width.value - collapsedWidth) / (expandedWidth - collapsedWidth)).coerceIn(0f, 1f) }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(lerp(colors.bg, Color.Black, 0.08f))
            .edgeLine(Edge.End, colors.lineSoft)
            .layout { measurable, constraints ->
                val w = constraints.constrainWidth(width.value.roundToPx())
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(w, placeable.height) { placeable.place(0, 0) }
            }
            .clipToBounds(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(expandedWidth)
                .padding(start = look.pad, end = look.pad, top = 18.dp, bottom = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 18.dp),
            ) {
                RailGlyph(glyph) {
                    Image(painterResource(Res.drawable.brand), contentDescription = null, modifier = Modifier.requiredSize(look.logo).clip(CircleShape))
                }
                Text(
                    "kobbler",
                    color = colors.textHi,
                    style = wordmarkStyle(),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 4.dp).graphicsLayer { alpha = reveal() },
                )
            }

            if (onSearchClick != null) {
                SidebarRow(
                    label = "Search",
                    icon = Lucide.Search,
                    isActive = searchSelected,
                    reveal = reveal,
                    glyph = glyph,
                    look = look,
                    onClick = onSearchClick,
                )
                Spacer(Modifier.height(8.dp))
            }

            // The rail is taller than a 1080p screen once every tab is listed, and its rows
            // are not focus targets (the Zone state machine drives selection), so nothing
            // brings the active row into view on its own.
            val listState = rememberLazyListState()
            val tail = remember(items) { items.indexOfLast { it.section !in ExtraSections } + 1 }
            val activeIdx = items.indexOfFirst { it.section == active }
            LaunchedEffect(activeIdx) {
                if (activeIdx < 0) return@LaunchedEffect
                val info = listState.layoutInfo
                val visible = info.visibleItemsInfo
                if (visible.isEmpty()) {
                    listState.scrollToItem(activeIdx)
                    return@LaunchedEffect
                }
                val viewport = info.viewportEndOffset - info.viewportStartOffset
                val row = visible.last()
                when {
                    activeIdx <= visible.first().index -> listState.animateScrollToItem(activeIdx)
                    // Land it against the bottom edge so stepping down moves one row, not a page.
                    activeIdx >= row.index -> {
                        listState.animateScrollToItem(activeIdx, -(viewport - row.size))
                        // The row under the divider is taller than the last one seen.
                        val landed = listState.layoutInfo.visibleItemsInfo.find { it.index == activeIdx } ?: return@LaunchedEffect
                        listState.animateScrollBy((landed.offset + landed.size - listState.layoutInfo.viewportEndOffset).coerceAtLeast(0).toFloat())
                    }
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(items, key = { _, item -> item.section }) { i, item ->
                    if (i == tail && i > 0) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = if (tvMode) 6.dp else 12.dp).fillMaxWidth().height(1.dp).background(colors.lineSoft))
                    }
                    SidebarRow(
                        label = item.label,
                        icon = item.icon,
                        badgeCount = item.badgeCount,
                        isActive = item.section == active && !searchSelected && !accountSelected,
                        reveal = reveal,
                        glyph = glyph,
                        look = look,
                        onClick = { onSelect(item.section) },
                    )
                }
            }

            if (tvMode) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(colors.lineSoft))
                AccountRow(profile, unread, accountSelected, glyph, reveal, onAccountClick)
            }
        }
    }
}

/** A remote has no top corner to reach for, so a TV's account sits at the foot of the menu. */
@Composable
private fun AccountRow(profile: Profile?, unread: Int, selected: Boolean, glyph: Dp, reveal: () -> Float, onClick: () -> Unit) {
    val colors = KobappTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(TvRail.row)
            .clip(RowShape)
            .drawBehind { if (selected) drawActive(colors.action, glyph, reveal()) }
            .clickable(onClickLabel = "Account", onClick = onClick),
    ) {
        RailGlyph(glyph) { WithUnreadDot(unread) { AccountAvatar(profile, TvRail.logo) } }
        Text(
            profile?.displayName ?: "Account",
            color = if (selected) colors.onAction else colors.textMd,
            style = KobappTheme.type.body.inMenuFace(),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = false,
            modifier = Modifier.weight(1f).padding(end = 12.dp).graphicsLayer { alpha = reveal() },
        )
    }
}

private val RowShape = RoundedCornerShape(10.dp)

/** The rail only shows a row's first square, so the block grows with it. */
private fun DrawScope.drawActive(color: Color, square: Dp, reveal: Float) =
    drawRoundRect(color, size = size.copy(width = lerp(square.toPx(), size.width, reveal)), cornerRadius = CornerRadius(10.dp.toPx()))

@Composable
private fun SidebarRow(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    reveal: () -> Float,
    glyph: Dp,
    look: RailLook,
    onClick: () -> Unit,
    badgeCount: Int = 0,
) {
    val colors = KobappTheme.colors
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val tint = if (isActive) colors.onAction else if (hovered) colors.textHi else colors.textMd

    // No side padding: the rail's width is clamped by the animating window, so any would come
    // straight out of the leading glyph slot while it is narrow and walk the icon off its line.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(look.row)
            .clip(RowShape)
            .drawBehind {
                if (isActive) drawActive(colors.action, glyph, reveal()) else if (hovered) drawActive(colors.elev1, glyph, reveal())
            }
            .clickable(hover, indication = null, onClick = onClick),
    ) {
        RailGlyph(glyph) {
            Icon(
                icon, label,
                tint = tint,
                modifier = Modifier.requiredSize(look.icon),
            )
        }
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp).graphicsLayer { alpha = reveal() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = tint,
                style = KobappTheme.type.body.inMenuFace(),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            if (badgeCount > 0) {
                Box(
                    Modifier.clip(KobappTheme.shapes.pill).background(if (isActive) colors.onAction else colors.action)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(badgeCount.toString(), color = if (isActive) colors.action else colors.onAction, style = KobappTheme.type.caption)
                }
            }
        }
    }
}
