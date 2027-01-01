package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
    val (maxWidth, maxHeight) = when (LocalFormFactor.current) {
        FormFactor.Phone -> 260.dp to 84.dp
        FormFactor.TV -> 340.dp to 90.dp
        FormFactor.Desktop -> 460.dp to 130.dp
    }
    var shape by remember(logoUrl) { mutableStateOf(LogoShapes[logoUrl]) }
    // The full height is held until the logo's own is known, and a logo seen before opens at its own.
    AsyncImage(
        model = logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        onSuccess = { loaded ->
            val image = loaded.result.image
            if (image.width > 0 && image.height > 0) shape = (image.width.toFloat() / image.height).also { LogoShapes[logoUrl] = it }
        },
        onError = { failed = true },
        modifier = shape?.let { Modifier.widthIn(max = minOf(maxWidth, maxHeight * it)).aspectRatio(it) }
            ?: Modifier.widthIn(max = maxWidth).fillMaxWidth().height(maxHeight),
    )
}

private val LogoShapes = mutableStateMapOf<String, Float>()

@Composable
internal fun DetailTitle(title: String) = Text(title, style = KobappTheme.displayTitle, color = KobappTheme.colors.textHi)

@Composable
internal fun ReleaseLine(text: String) = Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd)
