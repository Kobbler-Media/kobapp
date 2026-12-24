package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import dev.kobbler.app.theme.KobappTheme

/** A channel's logo, or its name where it has none or the picture is dead. */
@Composable
internal fun ChannelLabel(
    name: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    logo: Modifier = Modifier.fillMaxWidth().fillMaxHeight(LogoShare),
) {
    var broken by remember(logoUrl) { mutableStateOf(false) }
    Box(modifier, contentAlignment = alignment) {
        if (logoUrl != null && !broken) {
            AsyncImage(
                model = logoUrl,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                alignment = alignment,
                onError = { broken = true },
                modifier = logo,
            )
        } else {
            Text(
                name,
                style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, lineHeight = KobappTheme.type.caption.lineHeight),
                color = KobappTheme.colors.textHi,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val LogoShare = 0.46f
