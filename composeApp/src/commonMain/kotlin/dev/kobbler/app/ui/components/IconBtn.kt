package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import dev.kobbler.kobfocus.focusKey

/** Material's IconButton is 48dp whatever size it is given, so beside others its focus ring covers them or is cut off. */
@Composable
internal fun IconBtn(
    icon: ImageVector,
    description: String,
    focusKey: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preferredEntry: Boolean = false,
    menuOpen: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .focusKey(focusKey, preferredEntry = preferredEntry)
            .tvAutoGlow(cornerRadiusDp = 999f, scale = 1.08f)
            .clip(CircleShape)
            .then(if (menuOpen) Modifier.background(MenuOpenShade) else Modifier)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}
