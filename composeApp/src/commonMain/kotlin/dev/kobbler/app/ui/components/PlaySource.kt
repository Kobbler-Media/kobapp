package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme

/** Play is the library's or this device's copy; Stream is the internet's. */
fun playLabel(started: Boolean, streams: Boolean): String = when {
    streams -> if (started) "Resume stream" else "Stream"
    else -> if (started) "Resume" else "Play"
}

fun playIcon(streams: Boolean): ImageVector = if (streams) Icons.Outlined.Cloud else Icons.Outlined.PlayArrow

@Composable
fun StreamBadge(modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    Icon(
        Icons.Outlined.Cloud,
        contentDescription = "Streams from the internet",
        tint = colors.textHi,
        modifier = modifier
            .background(colors.bg.copy(alpha = 0.78f), RoundedCornerShape(50))
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .size(14.dp),
    )
}
