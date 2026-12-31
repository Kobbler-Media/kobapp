package dev.kobbler.app.ui.components

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobplayer.ui.HoverLabel

@Composable
internal fun LabelledIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = KobappTheme.colors.textHi,
    style: KobButtonStyle = KobButtonStyle.Bare,
) {
    HoverLabel(label) {
        KobButton(onClick, modifier, style, KobButtonSize.Round, enabled) {
            Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = tint.alpha * 0.5f), modifier = Modifier.size(22.dp))
        }
    }
}
