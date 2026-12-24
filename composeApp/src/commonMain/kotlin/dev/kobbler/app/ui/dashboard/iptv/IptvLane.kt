package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.dashboard.livetv.ChannelLane
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.guidePointer

@Composable
internal fun IptvLane(
    row: IptvRow,
    focusKey: String,
    clock: GuideClock,
    metrics: IptvMetrics,
    labelWidth: Dp,
    follows: Follows,
    actions: IptvActions,
    modifier: Modifier = Modifier,
    preferredEntry: Boolean = false,
) {
    val colors = KobappTheme.colors
    val channel = row.channel
    val tv = LocalFormFactor.current == FormFactor.TV
    ChannelLane(
        focusKey = focusKey,
        name = channel.name,
        cells = row.cells,
        clock = clock,
        at = { null },
        height = metrics.laneHeight,
        follows = follows,
        preferredEntry = preferredEntry,
        modifier = modifier,
        label = {
            Row(Modifier.width(labelWidth).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .guidePointer(onHold = { actions.onMore(IptvPick.Programme(channel, null)) }, onTap = { actions.onOpenChannel(channel) })
                        .semantics { contentDescription = "${channel.name} schedule" },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        iptvName(channel.name),
                        style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
                        color = colors.textHi,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!tv) {
                    val label = "${if (channel.isFavourite) "Remove favourite" else "Add favourite"} ${channel.name}"
                    Icon(
                        if (channel.isFavourite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = label,
                        tint = if (channel.isFavourite) colors.accIptv else colors.textLo,
                        modifier = Modifier
                            .clip(CircleShape)
                            .focusProperties { canFocus = false }
                            .clickable { actions.onToggleFavourite(channel) }
                            .padding(8.dp)
                            .size(17.dp),
                    )
                } else if (channel.isFavourite) {
                    Icon(Icons.Outlined.Favorite, contentDescription = null, tint = colors.accIptv, modifier = Modifier.padding(end = 8.dp).size(13.dp))
                }
            }
        },
        onPick = { cell -> actions.play(channel, cell, clock.now) },
        onMore = { cell -> actions.onMore(IptvPick.Programme(channel, cell)) },
    )
}
