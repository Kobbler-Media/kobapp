package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.CardAction
import dev.kobbler.app.ui.components.CardMenu
import dev.kobbler.app.ui.components.MarqueeLine
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.dashboard.calendar.monthNameShort
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

const val UpcomingCardTag = "upcoming-card"

private val CardHeight = 96.dp
private val ThumbWidth = 64.dp

// A TV's wide card has no room left for an episode name once the poster is beside it.
private const val TvWiden = 1.3f

internal class UpcomingQueue(val items: List<UpcomingItem>, val hide: (String) -> Unit)

@Composable
internal fun rememberUpcomingQueue(fetched: List<UpcomingItem>): UpcomingQueue {
    val hidden = remember(fetched) { mutableStateSetOf<String>() }
    val shown by remember(fetched, hidden) { derivedStateOf { fetched.filterNot { it.id in hidden } } }
    return remember(shown, hidden) { UpcomingQueue(shown) { hidden += it } }
}

internal fun comingLabel(date: LocalDate, today: LocalDate): String {
    val days = date.toEpochDays() - today.toEpochDays()
    return when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days in 2L..6L -> date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        date.year == today.year -> "${monthNameShort(date.month.number)} ${date.day}"
        else -> "${monthNameShort(date.month.number)} ${date.day}, ${date.year}"
    }
}

@Composable
internal fun UpcomingCard(
    item: UpcomingItem,
    api: KobblerApi,
    onHide: (String) -> Unit,
    onClick: (UpcomingItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val accent = colors.accentForMediaType(item.mediaType)
    val focus = rememberTvFocusState()
    var showMenu by remember { mutableStateOf(false) }
    val menuAnchor = remember { FocusRequester() }
    val actions = remember(item, api, onHide) {
        listOf(
            CardAction("Not interested", {
                onHide(item.id)
                HideScope.launch { runCatching { api.dismissUpNext(item.mediaType, item.id) } }
            }, Icons.Outlined.VisibilityOff),
        )
    }
    Box(
        modifier
            .testTag(UpcomingCardTag)
            .width(KobappTheme.dimens.wideCardWidth * if (LocalFormFactor.current == FormFactor.TV) TvWiden else 1f)
            .height(CardHeight)
            .focusRequester(menuAnchor)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, { showMenu = true }) { onClick(item) }
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, accent),
    ) {
        CardMenu(actions, showMenu, menuAnchor, accent) { showMenu = false }
        Row(
            Modifier.fillMaxSize().clip(KobappTheme.shapes.card).background(colors.bg.copy(alpha = 0.62f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StripedArt(item.imageUrl, accent, Modifier.width(ThumbWidth).fillMaxHeight())
            Column(
                Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    remember(item.date) { comingLabel(item.date, localToday()) },
                    style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accCal,
                    maxLines = 1,
                )
                MarqueeLine(item.title, KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), colors.textHi, focus)
                item.subtitle?.let { MarqueeLine(it, KobappTheme.type.caption, colors.textMd, focus) }
            }
        }
    }
}

@Composable
internal fun CalendarCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    Column(
        modifier
            .width(120.dp)
            .height(CardHeight)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null, onClick)
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, colors.accCal)
            .clip(KobappTheme.shapes.card)
            .background(colors.bg.copy(alpha = 0.62f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = colors.accCal, modifier = Modifier.size(24.dp))
        Text("Calendar", style = KobappTheme.type.bodySm, color = colors.textHi)
    }
}
