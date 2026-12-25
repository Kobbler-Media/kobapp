package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow

/** The last card of a row, on to the page with all of it. */
@Composable
internal fun RowEndCard(label: String, icon: ImageVector, accent: Color, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    Column(
        modifier
            .width(120.dp)
            .height(height)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null, onClick)
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, accent)
            .clip(KobappTheme.shapes.card)
            .background(colors.bg.copy(alpha = 0.62f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        Text(label, style = KobappTheme.type.bodySm, color = colors.textHi)
    }
}

@Composable
internal fun SeeAllCard(onClick: () -> Unit, modifier: Modifier = Modifier) =
    RowEndCard("See all", Icons.AutoMirrored.Outlined.ArrowForward, KobappTheme.colors.accHome, KobappTheme.dimens.posterWidth * 1.5f, onClick, modifier)
