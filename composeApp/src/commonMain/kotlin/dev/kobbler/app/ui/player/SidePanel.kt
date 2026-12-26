package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.then
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.ArtTint
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.dashboard.livetv.GuideLight
import dev.kobbler.app.ui.dashboard.livetv.surface
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.kobfocus.LocalFocusVisibility
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.RoundButton
import dev.kobbler.kobplayer.ui.rowSize

/** Room at the left where the picture fades into the panel. */
internal fun sidePanelFade(formFactor: FormFactor): Dp = if (formFactor == FormFactor.TV) 57.dp else if (formFactor == FormFactor.Phone) 46.dp else 72.dp

/** Moves the list clear of the button beside its foot, which stays under the thumb. */
private val CloseClearance = 8.dp

internal fun sidePanelWidth(formFactor: FormFactor, screen: Dp): Dp = when (formFactor) {
    FormFactor.TV -> 435.dp
    FormFactor.Desktop -> 500.dp
    FormFactor.Phone -> (screen * 0.34f).coerceIn(280.dp, 340.dp) + sidePanelFade(formFactor)
}

/**
 * A list over the right of the picture, on every layout. The picture keeps its size and shows
 * through the panel's faded edge.
 */
@Composable
internal fun BoxScope.SidePanel(
    key: String,
    formFactor: FormFactor,
    width: Dp,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    closeLabel: String? = null,
    /** On a phone beside the foot of the list, where the thumb is already; on a desktop beside its head. */
    closeAtEnd: Boolean = false,
    /** The room its left edge takes to fade in; none when the panel is the whole screen. */
    fade: Dp = sidePanelFade(formFactor),
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg = KobappTheme.colors.bg
    val phone = formFactor == FormFactor.Phone
    val clear = if (phone && closeLabel != null && !closeAtEnd) CloseClearance else 0.dp
    Box(
        modifier.align(Alignment.CenterEnd).width(width).fillMaxHeight()
            .background(Brush.horizontalGradient(0f to if (fade > 0.dp) Color.Transparent else bg, fade / width * 0.55f to bg.copy(alpha = if (fade > 0.dp) 0.82f else 1f), fade / width to bg))
            .pointerInput(Unit) { detectTapGestures {} }
            .focusKeyGroup(key)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || (event.key != Key.Back && event.key != Key.Escape)) return@onPreviewKeyEvent false
                onDismiss()
                true
            },
    ) {
        Column(
            Modifier.fillMaxSize().then(if (fade == 0.dp) Modifier.windowInsetsPadding(kobChromeInsets) else Modifier).padding(start = (if (fade == 0.dp) 16.dp else fade) + clear, end = (if (formFactor == FormFactor.TV) 30.dp else 20.dp) - clear, top = if (formFactor == FormFactor.TV) 24.dp else 12.dp),
            content = content,
        )
        if (closeLabel != null && formFactor != FormFactor.TV) {
            val corner = BiasAlignment(horizontalBias = if (closeAtEnd) 1f else -1f, verticalBias = if (phone) 1f else -1f)
            PanelClose(closeLabel, onDismiss, Modifier.align(corner).padding(start = if (phone) 0.dp else 12.dp, end = if (closeAtEnd) 20.dp else 0.dp, top = 12.dp, bottom = 12.dp))
        }
    }
}

/** Keeps words at the foot of the screen readable over a bright picture. */
@Composable
internal fun BoxScope.FootShade() {
    val bg = KobappTheme.colors.bg
    Box(Modifier.matchParentSize().background(remember(bg) { Brush.verticalGradient(0.5f to bg.copy(alpha = 0f), 1f to bg.copy(alpha = 0.92f)) }))
}

@Composable
internal fun PanelClose(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RoundButton(label, Icons.Outlined.Close, onClick, playerColors(), 48.dp, 22.dp, modifier, fill = KobappTheme.colors.elev2)
}

@Composable
internal fun PanelTab(text: String, on: Boolean, focusKey: String, onClick: () -> Unit, leading: ImageVector? = null) {
    val colors = playerColors()
    val size = rowSize(LocalFormFactor.current.playerChrome())
    PillButton(
        text, onClick, colors, size, Modifier.focusKey(focusKey, entryEligible = false),
        icon = leading, chosen = on, fill = Color.Transparent, described = false,
    )
}

/** A row of the panel: something at the left to know it by, then a card in the art's own colour. */
@Composable
internal fun PanelRow(
    focusKey: String,
    preferredEntry: Boolean,
    current: Boolean,
    tint: ArtTint?,
    height: Dp,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    empty: Boolean = false,
    chosen: Boolean = false,
    base: Color? = null,
    lead: @Composable () -> Unit,
    card: @Composable BoxScope.() -> Unit,
) {
    val focus = rememberTvFocusState()
    val shape = RoundedCornerShape(10.dp)
    val lit = chosen || (focus.isFocused && LocalFocusVisibility.current.visible)
    val surface = base?.let { if (lit) lerp(it, KobappTheme.colors.textHi, 0.16f) else if (current) lerp(it, KobappTheme.colors.textHi, 0.08f) else it } ?: tint.surface(if (lit) GuideLight.Selected else if (current) GuideLight.Watched else GuideLight.OnNow)
    Row(
        Modifier.fillMaxWidth().height(height)
            .focusKey(focusKey, preferredEntry = preferredEntry)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .tvClickable(focus, onHold, onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(shape)
                .then(if (empty) Modifier.border(1.dp, KobappTheme.colors.line, shape) else Modifier.background(surface))
                .then(if (lit) Modifier.border(3.dp, KobappTheme.colors.textHi, shape) else Modifier),
            content = card,
        )
    }
}

/** How far above the foot of a list a row can sit and still be under the thumb that opened it. */
private val ThumbReach = 165.dp

/** Room above a list whose playing row, being near the start, would otherwise be out of reach. */
internal fun thumbListTop(index: Int?, rowHeight: Dp, gap: Dp, viewport: Dp): Dp =
    if (index == null) 8.dp else maxOf(8.dp, viewport - rowHeight - ThumbReach - (rowHeight + gap) * index)

/** Opens on [index], in the middle, from its first frame: a list seen scrolling there reads as a jump. */
@Composable
internal fun rememberPanelListState(index: Int?, rowHeight: Dp, gap: Dp, viewport: Dp, of: Any?, thumb: Boolean): LazyListState {
    val state = rememberLazyListState()
    val middle = (viewport - rowHeight) / 2 - gap
    // The middle of a tablet is out of reach of the button that opened this.
    val before = with(LocalDensity.current) { (if (thumb) maxOf(middle, viewport - rowHeight - ThumbReach) else middle).coerceAtLeast(0.dp).roundToPx() }
    val placedFor = remember(state) { mutableStateOf<Any?>(null) }
    val place = of to index
    if (placedFor.value != place) {
        placedFor.value = place
        state.requestScrollToItem(index ?: 0, if (index == null) 0 else -before)
    }
    return state
}

@Composable
internal fun PanelTitleRow(text: String, end: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = KobappTheme.type.h3, color = KobappTheme.colors.textHi, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }
}

@Composable
internal fun ColumnScope.PanelLoading() {
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = KobappTheme.colors.textMd, modifier = Modifier.size(28.dp))
    }
}
