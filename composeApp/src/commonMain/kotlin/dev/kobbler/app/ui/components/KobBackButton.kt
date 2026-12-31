package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.focusKey

val BackButtonSize: Dp = 36.dp

private val BackButtonTouchTarget: Dp = 48.dp

// Where the search bar's row centres its back button against the query field, so leaving
// search for a page that pins its own never moves the button under the thumb.
val BackButtonTop: Dp = 10.dp

fun BackButtonGutter(formFactor: FormFactor, pageGutter: Dp): Dp =
    if (formFactor == FormFactor.Phone) 10.dp else pageGutter

@Composable
fun KobBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = KobappTheme.accent,
) {
    val colors = KobappTheme.colors
    KobButton(
        onClick = onBack,
        style = KobButtonStyle.Ghost,
        size = KobButtonSize.Icon,
        accent = accent,
        // No .clip here — a clip ahead of KobButton's ring modifier crops the focus ring away.
        cornerRadiusDp = BackButtonSize.value / 2f,
        modifier = modifier
            .overhang(footprint = BackButtonSize, reach = if (LocalFormFactor.current == FormFactor.TV) BackButtonSize else BackButtonTouchTarget)
            // Edgeless, so it reads as shade on a poster rather than a plate, but keeps a white
            // arrow legible over pale art.
            .drawBehind {
                val radius = (BackButtonSize / 2).toPx()
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.Black.copy(alpha = 0.5f),
                        0.6f to Color.Black.copy(alpha = 0.3f),
                        1f to Color.Transparent,
                        radius = radius,
                    ),
                    radius = radius,
                )
            },
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = "Back",
            tint = colors.textHi,
            modifier = Modifier.size(22.dp),
        )
    }
}

// Lays out at [footprint] so every placement lines up with the search bar's, while the node
// inside reaches [reach]: Compose's own touch-target expansion loses to any closer tappable,
// such as the search field beside it.
private fun Modifier.overhang(footprint: Dp, reach: Dp): Modifier = layout { measurable, _ ->
    val outer = footprint.roundToPx()
    val inner = reach.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(inner, inner))
    layout(outer, outer) { placeable.place((outer - inner) / 2, (outer - inner) / 2) }
}

// TV has none: it would float outside the D-pad graph, and the remote's BACK already unwinds.
@Composable
fun KobBackButtonPinned(
    onBack: () -> Unit,
    formFactor: FormFactor,
    modifier: Modifier = Modifier,
    accent: Color = Color.Unspecified,
) {
    if (formFactor == FormFactor.TV) return
    val dimens = KobappTheme.dimens
    val gutter = if (formFactor == FormFactor.Phone) dimens.pageGutterPhone else dimens.pageGutter
    Box(modifier.safeTopPadding().padding(start = BackButtonGutter(formFactor, gutter), top = BackButtonTop)) {
        KobBackButton(onBack, accent = if (accent != Color.Unspecified) accent else KobappTheme.accent)
    }
}

/** A page's title line behind its back arrow. Its controls line up with the page, not with the title. */
@Composable
fun KobBackHeader(
    title: String,
    accent: Color,
    onBack: () -> Unit,
    formFactor: FormFactor,
    pageGutter: Dp,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    secondaryRow: (@Composable () -> Unit)? = null,
) {
    val tv = formFactor == FormFactor.TV
    val gap = KobappTheme.dimens.s2
    Box(modifier.fillMaxWidth().padding(start = pageGutter, end = pageGutter, top = BackButtonTop)) {
        BrowseHeader(
            title = title,
            accent = accent,
            compact = formFactor == FormFactor.Phone,
            trailing = trailing,
            secondaryRow = secondaryRow,
            lead = if (tv) null else {
                {
                    KobBackButton(
                        onBack,
                        Modifier
                            .outdent(pageGutter - BackButtonGutter(formFactor, pageGutter))
                            .padding(end = gap)
                            .focusKey("back", entryEligible = false),
                    )
                }
            },
        )
    }
}

/** Starts [by] further out, and takes that much less room. */
private fun Modifier.outdent(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val out = by.roundToPx()
    layout(placeable.width - out, placeable.height) { placeable.place(-out, 0) }
}
