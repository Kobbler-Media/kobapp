package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.ButtonWeight
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionsMenu
import dev.kobbler.app.ui.components.OptionsNote
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.components.trackConfirmHold
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.detail.RowActionMenuEntry
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

internal val RowInset = 8.dp
private val RowRadius = 14.dp

/**
 * One episode: the [still] plays and the words open its page. An episode with no page to open, as in a
 * show the library lacks, opens out the rest of its description in place.
 */
@Composable
internal fun EpisodeRow(
    episode: Episode,
    accent: Color,
    isCurrent: Boolean,
    onPlay: (() -> Unit)?,
    onDetails: (() -> Unit)?,
    menu: List<RowAction>,
    note: String?,
    airsSoon: Boolean,
    modifier: Modifier = Modifier,
    entry: FocusRequester? = null,
    still: @Composable (width: Dp, playShown: Boolean, place: Modifier) -> Unit,
) {
    val formFactor = LocalFormFactor.current
    val phone = formFactor == FormFactor.Phone
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    val openMenu = if (menu.isEmpty()) null else ({ menuOpen = true })
    // The picture, the words and the menu start level, or the arrows take the one that starts lower for
    // what is below. A TV centres them instead.
    val level = if (formFactor == FormFactor.TV) 0.dp else RowInset
    Row(
        modifier = modifier
            .fillMaxWidth()
            // The picture stands on the page's edge, and what lights up behind it reaches past.
            .bleedHorizontally(RowInset)
            .focusKeyGroup("episode.${episode.number}")
            .background(if (isCurrent) accent.copy(alpha = 0.08f) else Color.Transparent, RoundedCornerShape(RowRadius))
            .focusGroup()
            .trackConfirmHold(),
        verticalAlignment = if (formFactor == FormFactor.TV) Alignment.CenterVertically else Alignment.Top,
    ) {
        PlayableStill(episode, onPlay, openMenu, formFactor, if (onPlay != null) entry else null, still)
        var expanded by remember { mutableStateOf(false) }
        val hasMore = !airsSoon && !episode.synopsis.isNullOrBlank()
        val press = onDetails ?: if (hasMore) ({ expanded = !expanded }) else null
        val hover = remember { MutableInteractionSource() }
        val hovered by hover.collectIsHoveredAsState()
        EpisodeWords(
            episode, isCurrent, accent, airsSoon,
            lines = if (expanded) Int.MAX_VALUE else if (phone) 0 else 2,
            Modifier
                .weight(1f)
                .padding(top = level)
                .then(if (entry != null && onPlay == null && press != null) Modifier.focusRequester(entry) else Modifier)
                .then(
                    if (press == null && openMenu == null) Modifier else Modifier
                        .focusKey("about", entryEligible = false)
                        .tvAutoGlow(cornerRadiusDp = 8f, scale = TvFocusScale.None)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .combinedClickable(hover, indication = null, onLongClick = openMenu, onClick = press ?: {}),
                )
                .padding(horizontal = if (phone) 4.dp else 8.dp)
                .padding(top = RowInset - level + 2.dp, bottom = RowInset + 2.dp)
                .animateContentSize(),
            lit = hovered && press != null,
        )
        if (openMenu != null) {
            Box(Modifier.padding(top = level, start = if (formFactor == FormFactor.TV) 6.dp else 0.dp, end = if (formFactor == FormFactor.Phone) 0.dp else 6.dp)) {
                IconBtn(
                    icon = Lucide.Ellipsis,
                    description = "Episode ${episode.number} options",
                    focusKey = "more",
                    tint = KobappTheme.colors.textMd,
                    onClick = openMenu,
                    menuOpen = menuOpen,
                    modifier = (if (entry != null && onPlay == null && press == null) Modifier.focusRequester(entry) else Modifier).focusRequester(anchor).size(if (formFactor == FormFactor.TV) 40.dp else 44.dp),
                )
                OptionsMenu(menuOpen, episode.title, anchor, onClose = { menuOpen = false }) { close ->
                    if (note != null) OptionsNote(note)
                    menu.forEach { RowActionMenuEntry(it, accent, close) }
                }
            }
        }
    }
}

@Composable
private fun PlayableStill(
    episode: Episode,
    onPlay: (() -> Unit)?,
    openMenu: (() -> Unit)?,
    formFactor: FormFactor,
    entry: FocusRequester?,
    still: @Composable (width: Dp, playShown: Boolean, place: Modifier) -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val press = if (onPlay == null) Modifier else (if (entry != null) Modifier.focusRequester(entry) else Modifier)
        .onFocusChanged { focused = it.isFocused }
        .focusKey("play")
        .tvAutoGlow(cornerRadiusDp = StillRadius.value, scale = TvFocusScale.None)
        .pointerHoverIcon(PointerIcon.Hand)
        .combinedClickable(hover, indication = null, role = Role.Button, onClickLabel = "Play", onLongClick = openMenu, onClick = onPlay)
        .semantics { contentDescription = "Play episode ${episode.number}" }
    Box(Modifier.padding(RowInset)) {
        val width = when (formFactor) {
            FormFactor.Phone -> 132.dp
            FormFactor.TV -> 170.dp
            FormFactor.Desktop -> 200.dp
        }
        still(width, onPlay != null && (formFactor == FormFactor.Phone || hovered || (focused && focusDecorated())), press)
    }
}

@Composable
private fun EpisodeWords(episode: Episode, isCurrent: Boolean, accent: Color, airsSoon: Boolean, lines: Int, modifier: Modifier, lit: Boolean = false) {
    val colors = KobappTheme.colors
    val today = remember { localToday() }
    val line = listOfNotNull(
        "E${episode.number}",
        episode.airDate?.let { airDateLabel(it, today) },
        episode.duration?.takeIf { !airsSoon },
    ).joinToString(" · ")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            episode.title,
            style = KobappTheme.type.body.copy(fontWeight = ButtonWeight),
            color = if (lit) colors.action else if (airsSoon) colors.textMd else colors.textHi,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val small = KobappTheme.type.bodySm
        Text(
            line,
            style = small,
            color = if (isCurrent) accent else colors.textLo,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = small.fontSize, stepSize = 0.5.sp),
        )
        val synopsis = episode.synopsis?.takeIf { !airsSoon && it.isNotBlank() }
        if (synopsis != null && lines > 0) {
            Text(
                synopsis,
                style = KobappTheme.type.bodySm,
                color = colors.textLo,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp).widthIn(max = 760.dp),
            )
        }
    }
}
