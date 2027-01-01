package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor

@Composable
internal fun DetailTitle(title: String, logoUrl: String?) {
    if (logoUrl.isNullOrBlank()) return DetailTitle(title)
    var failed by remember(logoUrl) { mutableStateOf(false) }
    if (failed) return DetailTitle(title)
    val (width, height) = when (LocalFormFactor.current) {
        FormFactor.Phone -> 260.dp to 84.dp
        FormFactor.TV -> 340.dp to 90.dp
        FormFactor.Desktop -> 460.dp to 130.dp
    }
    // The full height is held from the start, so the page below does not move when the logo lands.
    AsyncImage(
        model = logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        onError = { failed = true },
        modifier = Modifier.widthIn(max = width).fillMaxWidth().height(height),
    )
}

@Composable
internal fun DetailTitle(title: String) = Text(title, style = KobappTheme.displayTitle, color = KobappTheme.colors.textHi)

@Composable
internal fun ReleaseLine(text: String) = Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd)
