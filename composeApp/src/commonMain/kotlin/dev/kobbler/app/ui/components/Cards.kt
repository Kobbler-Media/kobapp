package dev.kobbler.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import dev.kobbler.app.ui.offline.OfflineBadge

import coil3.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LibraryStatus
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.VIDEO_RATING_OUT_OF
import dev.kobbler.app.ui.detail.formatRating
import dev.kobbler.app.theme.ratingColor

// Shared instances, not per-composition copies: background() caches its shader against
// the Brush identity, so a fresh equal instance still rebuilds the shader.
private val TitleScrim = Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color(0x8C0A0806), 1f to Color(0xE60A0806))
private val TagBacking = Color(0xB80C0A08)
private val BottomScrim = Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))
private val CoverShape = RoundedCornerShape(4.dp)

/** Posters under this keep their art clean until pointed at. */
val LocalQuietPosters = staticCompositionLocalOf { false }

@Composable
fun PosterCard(
    title: String,
    imageUrl: String,
    subtitle: String? = null,
    accentColor: Color? = null,
    statusBadge: LibraryStatus? = null,
    badge: String? = null,
    progress: Float? = null,
    contextMenuItems: List<CardAction> = emptyList(),
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    width: Dp? = null,
    offline: Boolean = false,
    watched: Boolean = false,
    checked: Boolean? = null,
    score: Float? = null,
) {
    val dimens = KobappTheme.dimens
    val colors = KobappTheme.colors
    val acc = accentColor ?: KobappTheme.accent
    val shape = KobappTheme.shapes.poster
    var showMenu by remember { mutableStateOf(false) }
    val menuAnchor = remember { FocusRequester() }
    val focus = rememberTvFocusState()
    val quiet = LocalQuietPosters.current && imageUrl.isNotBlank()
    var hovered by remember { mutableStateOf(false) }
    val caption by animateFloatAsState(if (!quiet || hovered || focus.isFocused) 1f else 0f, tween(180))
    val placeholder = remember(colors.elev2, acc) {
        Brush.linearGradient(listOf(lerp(colors.elev2, acc, 0.30f), colors.elev2))
    }

    Column(
        // The focus scale is drawn, never a graphicsLayer: LayoutCoordinates carry layer
        // transforms, so a scaled focusable reports bounds 4% larger than its slot and the
        // lazy grid scrolls to reveal the overhang on every left/right press.
        modifier = modifier
            .width(width ?: dimens.posterWidth)
            .focusRequester(menuAnchor)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(if (quiet) Modifier.onHover { hovered = it } else Modifier)
            .tvClickable(focus, onLongClick ?: if (contextMenuItems.isNotEmpty()) { { showMenu = true } } else null, onClick)
            .tvFocusGlow(focus, 8.dp.value, TvFocusScale.Standard, acc),
    ) {
        // Every layer here is paid on every card of every rail and grid, each frame the
        // row moves: the placeholder goes once the art covers it.
        var artShown by remember(imageUrl) { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .drawBehind { if (!artShown) drawRect(placeholder) },
        ) {
            FadeInImage(
                model = imageUrl,
                contentDescription = null,
                onShown = { artShown = true },
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(if (quiet) Modifier.graphicsLayer { alpha = caption } else Modifier)
                    .background(TitleScrim)
                    .padding(start = 9.dp, end = 9.dp, top = 28.dp, bottom = 9.dp),
            ) {
                Text(
                    title,
                    style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textHi,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrEmpty()) MarqueeLine(subtitle, KobappTheme.type.small, colors.textHi.copy(alpha = 0.85f), focus)
            }
            Column(Modifier.padding(7.dp).align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    badge != null -> CardTag { Text(badge, color = colors.textHi, style = KobappTheme.type.small) }
                    score != null && score > 0f -> ScoreTag(score)
                }
                if (offline) OfflineBadge(label = null)
            }
            Column(Modifier.padding(7.dp).align(Alignment.TopEnd), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (statusBadge != null) {
                    val pill = when (statusBadge) {
                        LibraryStatus.InLibrary -> PillStatus.InLibrary
                        LibraryStatus.Wanted -> PillStatus.Wanted
                        LibraryStatus.NotInLibrary -> PillStatus.NotInLibrary
                    }
                    StatusPill(pill)
                }
                if (watched) WatchedMark()
                if (checked != null) SelectMark(checked, acc)
            }
            if (progress != null && progress > 0f) CardProgress(progress, Modifier.align(Alignment.BottomCenter))
            CardMenu(title, contextMenuItems, showMenu, menuAnchor) { showMenu = false }
        }
    }
}

@Composable
private fun CardTag(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.clip(KobappTheme.shapes.pill).background(TagBacking).padding(horizontal = 7.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
)

@Composable
private fun ScoreTag(score: Float) = CardTag {
    val colors = KobappTheme.colors
    Icon(Lucide.Star, contentDescription = null, tint = ratingColor(score, VIDEO_RATING_OUT_OF, colors), modifier = Modifier.size(12.dp))
    Text(formatRating(score), color = colors.textHi, style = KobappTheme.type.small.copy(fontWeight = FontWeight.SemiBold))
}

/** How far in, along a card's bottom edge. */
@Composable
private fun CardProgress(progress: Float, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0.02f, 1f)).background(colors.action))
    }
}

@Composable
private fun SelectMark(checked: Boolean, accent: Color) {
    val colors = KobappTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (checked) accent else Color.Black.copy(alpha = 0.55f))
            .border(1.5.dp, if (checked) accent else Color.White.copy(alpha = 0.7f), CircleShape),
    ) {
        if (checked) {
            Icon(
                Lucide.Check,
                contentDescription = "Selected",
                tint = colors.bg,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun WideCard(
    title: String,
    subtitle: String?,
    imageUrl: String,
    backdropUrl: String? = null,
    logoUrl: String? = null,
    progress: Float,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 16f / 9f,
    onClick: () -> Unit = {},
    offline: Boolean = false,
    streams: Boolean = false,
    actions: List<CardAction> = emptyList(),
) {
    val dimens = KobappTheme.dimens
    val colors = KobappTheme.colors
    val acc = accentColor ?: KobappTheme.accent
    val shape = KobappTheme.shapes.card
    val focus = rememberTvFocusState()
    var showMenu by remember { mutableStateOf(false) }
    val menuAnchor = remember { FocusRequester() }
    val displayUrl = backdropUrl ?: imageUrl
    val placeholder = remember(colors.elev2, acc) {
        Brush.linearGradient(listOf(lerp(colors.elev2, acc, 0.35f), colors.elev2))
    }

    Column(
        modifier = modifier
            .width(dimens.wideCardWidth)
            .focusRequester(menuAnchor)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, if (actions.isNotEmpty()) { { showMenu = true } } else null, onClick)
            .tvFocusGlow(focus, 10.dp.value, TvFocusScale.Standard, acc),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(shape)
                .background(placeholder),
        ) {
            CardMenu(title, actions, showMenu, menuAnchor) { showMenu = false }
            if (backdropUrl != null) {
                FadeInImage(displayUrl, title, modifier = Modifier.fillMaxSize())
            } else {
                FadeInImage(
                    model = softenedArt(imageUrl),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.6f,
                )
                FadeInImage(
                    imageUrl, title,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(0.5f).align(Alignment.BottomCenter)
                    .background(BottomScrim),
            )
            if (offline) OfflineBadge(Modifier.padding(6.dp).align(Alignment.TopStart), label = null)
            if (streams) StreamBadge(Modifier.padding(6.dp).align(Alignment.TopEnd))
            Column(Modifier.align(Alignment.BottomStart).padding(dimens.s3)) {
                TitleOrLogo(title, logoUrl, focus)
                if (subtitle != null) {
                    MarqueeLine(subtitle, KobappTheme.type.caption, Color.White.copy(alpha = 0.7f), focus)
                }
            }
            if (progress > 0f) CardProgress(progress, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
fun BookCover(
    title: String,
    author: String?,
    imageUrl: String?,
    accentColor: Color? = null,
    progress: Float? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val colors = KobappTheme.colors
    val acc = accentColor ?: colors.accBooks
    val focus = rememberTvFocusState()
    val cover = remember(colors.elev3, colors.elev1, acc) {
        Brush.linearGradient(
            listOf(lerp(colors.elev3, acc, 0.30f), lerp(colors.elev1, acc, 0.18f)),
        )
    }
    Column(
        modifier = modifier
            .onFocusChanged { focus.isFocused = it.isFocused }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .tvFocusGlow(focus, 6.dp.value, TvFocusScale.Standard, acc),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3.2f)
                .clip(CoverShape)
                .border(1.dp, colors.line, CoverShape)
                .background(cover),
        ) {
            if (!imageUrl.isNullOrBlank()) {
                FadeInImage(imageUrl, title, modifier = Modifier.fillMaxSize())
            }
            // spine line (left)
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(2.dp).background(Color.Black.copy(alpha = 0.35f)))
            // page-edge stripes (right) — simple double-line + tint
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(3.dp).background(Color.Black.copy(alpha = 0.18f)))
            Column(
                Modifier
                    .padding(horizontal = 10.dp, vertical = 14.dp)
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(),
            ) {
                if (progress != null) {
                    Box(
                        Modifier.fillMaxWidth().height(3.dp).clip(KobappTheme.shapes.pill).background(Color.Black.copy(alpha = 0.35f)),
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(acc))
                    }
                }
            }
        }
        if (imageUrl.isNullOrBlank()) {
            Spacer(Modifier.height(KobappTheme.dimens.s2))
            Text(
                title, color = colors.textHi,
                style = KobappTheme.type.bodySm,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (author != null) {
                MarqueeLine(author.uppercase(), KobappTheme.type.label, colors.textLo, focus)
            }
        }
    }
}

@Composable
private fun TitleOrLogo(title: String, logoUrl: String?, focus: TvFocusState) {
    var failed by remember(logoUrl) { mutableStateOf(false) }
    if (logoUrl == null || failed) {
        MarqueeLine(title, KobappTheme.type.bodySm, Color.White, focus)
        return
    }
    AsyncImage(
        model = logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        onError = { failed = true },
        modifier = Modifier.fillMaxWidth(0.6f).height(40.dp).padding(bottom = 4.dp),
    )
}

@Composable
internal fun MarqueeLine(text: String, style: TextStyle, color: Color, focus: TvFocusState, modifier: Modifier = Modifier) =
    MarqueeLine(remember(text) { AnnotatedString(text) }, style, color, focus, modifier)

// Its own restart scope, so focus moving on or off a card recomposes the line that
// scrolls rather than the whole card.
@Composable
internal fun MarqueeLine(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    focus: TvFocusState,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.tvMarquee(focus.isFocused),
    )
}
