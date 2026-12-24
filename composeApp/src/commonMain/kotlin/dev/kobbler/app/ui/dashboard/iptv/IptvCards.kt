package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.ArtTint
import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappColors
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.dashboard.livetv.FollowedStar
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.GuideCardCorner
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.GuideLight
import dev.kobbler.app.ui.dashboard.livetv.LiveBadge
import dev.kobbler.app.ui.dashboard.livetv.ProgrammeTitle
import dev.kobbler.app.ui.dashboard.livetv.guideTimeLabel
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.parseLiveInstant
import dev.kobbler.app.ui.dashboard.livetv.surface
import dev.kobbler.kobfocus.focusKey

@Immutable
internal data class IptvMetrics(val cardWidth: Dp, val cardHeight: Dp, val artWidth: Dp, val tileWidth: Dp, val tileRows: Int, val laneHeight: Dp) {
    companion object {
        val Tv = IptvMetrics(cardWidth = 196.dp, cardHeight = 124.dp, artWidth = 220.dp, tileWidth = 148.dp, tileRows = 2, laneHeight = 54.dp)
        val Default = IptvMetrics(cardWidth = 252.dp, cardHeight = 164.dp, artWidth = 292.dp, tileWidth = 196.dp, tileRows = 3, laneHeight = 66.dp)
    }
}

/** A sport keeps one colour, so a row of cards sorts itself at a glance. */
private fun KobappColors.forCompetition(competition: String?): Color {
    val name = competition.orEmpty().uppercase()
    val accent = when {
        "NBA" in name -> accMovies
        "BASKETBALL" in name || "NCAAM" in name || "NCAAW" in name -> accHome
        "FOOTBALL" in name || "NFL" in name || "SOCCER" in name || "LEAGUE" in name -> accSports
        "HOCKEY" in name || "NHL" in name -> accCal
        "BASEBALL" in name || "MLB" in name || "CRICKET" in name -> accTv
        "GOLF" in name || "TENNIS" in name -> accNotif
        "MOTO" in name || "RACING" in name || "F1" in name -> accWanted
        else -> accIptv
    }
    return lerp(bg, accent, 0.38f)
}

@Composable
internal fun EventCard(event: IptvEvent, clock: GuideClock, metrics: IptvMetrics, follows: Follows, focusKey: String, onPick: () -> Unit, onMore: () -> Unit, preferredEntry: Boolean = false) {
    val colors = KobappTheme.colors
    val live by remember(event, clock) { derivedStateOf { event.isLive(clock.now) } }
    val starts = remember(event) { parseLiveInstant(event.startsAt) }
    val touch = LocalFormFactor.current != FormFactor.TV
    val focus = rememberTvFocusState()
    val fill = remember(event.competition, colors) { colors.forCompetition(event.competition) }
    Column(
        Modifier
            .size(metrics.cardWidth, metrics.cardHeight)
            .focusKey(focusKey, preferredEntry = preferredEntry)
            .tvFocusGlow(focus, cornerRadiusDp = GuideCardCorner.value, scale = TvFocusScale.None)
            .background(fill, RoundedCornerShape(GuideCardCorner))
            .tvClickable(focus, onMore, onPick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (live) LiveBadge("LIVE", colors.accLive) else EventLine(guideTimeLabel(starts))
            event.competition?.let { EventLine(it) }
        }
        Spacer(Modifier.weight(1f))
        event.followable.take(2).forEach { side ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val followed = follows.isFollowed(remember(side) { ProgrammeTitle(side) })
                Text(
                    side,
                    style = KobappTheme.type.h3.copy(fontWeight = FontWeight.Bold, fontSize = if (touch) 18.sp else 16.sp, lineHeight = if (touch) 21.sp else 19.sp),
                    color = colors.textHi,
                    maxLines = if (event.sides.isEmpty()) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (touch) CompactStar(side, followed) { follows.toggle(side, LiveFollow.Contains) } else if (followed) FollowedStar()
            }
        }
        val streams = if (event.channels.size == 1) "1 stream" else "${event.channels.size} streams"
        EventLine(listOfNotNull(starts?.takeIf { live }?.let { "Started ${it.localHhMm()}" }, streams).joinToString(" · "), Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun EventLine(text: String, modifier: Modifier = Modifier) {
    Text(text, style = KobappTheme.type.caption, color = KobappTheme.colors.textHi.copy(alpha = 0.76f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
private fun CompactStar(side: String, followed: Boolean, onClick: () -> Unit) {
    val colors = KobappTheme.colors
    Icon(
        if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
        contentDescription = "${if (followed) "Unfollow" else "Follow"} $side",
        tint = if (followed) colors.action else colors.textHi.copy(alpha = 0.7f),
        // Fills the height of its line, and reaches the card's edge: the two sit 24dp apart.
        modifier = Modifier.clip(CircleShape).focusProperties { canFocus = false }.clickable(onClick = onClick).padding(4.dp).size(20.dp),
    )
}

/** A picture with its name across the foot: a show that never stops, or a followed programme. */
@Composable
internal fun ArtCard(
    title: String,
    detail: String?,
    imageUrl: String?,
    tint: ArtTint?,
    width: Dp,
    height: Dp,
    focusKey: String,
    named: Boolean,
    onPick: () -> Unit,
    onMore: () -> Unit,
    followed: Boolean = false,
    preferredEntry: Boolean = false,
) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val shade = remember { Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f)) }
    val caption = named || imageUrl == null
    Box(
        contentAlignment = Alignment.BottomStart,
        modifier = Modifier
            .size(width, height)
            .focusKey(focusKey, preferredEntry = preferredEntry)
            .tvFocusGlow(focus, cornerRadiusDp = 10f, scale = TvFocusScale.None)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.surface(GuideLight.Card))
            .tvClickable(focus, onMore, onPick)
            .semantics { if (!caption) contentDescription = title },
    ) {
        if (imageUrl != null) {
            AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (caption) Box(Modifier.matchParentSize().background(shade))
        }
        if (caption) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                if (followed) FollowedStar()
                Text(
                    listOfNotNull(title, detail).joinToString(", "),
                    style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textHi,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (followed) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { FollowedStar(18.dp) }
        }
    }
}
