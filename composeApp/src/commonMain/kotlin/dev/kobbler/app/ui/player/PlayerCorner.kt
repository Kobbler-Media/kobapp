package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.softenedArt
import dev.kobbler.app.ui.kobChromeInsets

/** The film's own picture behind whatever is said about it, darker towards the words in the corner. */
@Composable
internal fun StartArt(state: GlobalPlayerState) {
    val base = Color(0xFF0C0A08)
    val art = state.backdropUrl ?: state.posterUrl?.let { softenedArt(it) } ?: return
    FadeInImage(art, contentDescription = null, modifier = Modifier.fillMaxSize(), alpha = 0.75f)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(0.25f to Color.Transparent, 1f to base.copy(alpha = 0.88f)))
            drawRect(Brush.horizontalGradient(0f to base.copy(alpha = 0.6f), 0.7f to Color.Transparent))
        },
    )
}

/** Where the player says things that are not about the picture playing: bottom left on every screen. */
@Composable
internal fun BoxScope.PlayerCorner(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val formFactor = LocalFormFactor.current
    val side = when (formFactor) {
        FormFactor.Phone -> 20.dp
        FormFactor.Desktop -> 40.dp
        FormFactor.TV -> 48.dp
    }
    Column(
        modifier
            .align(Alignment.BottomStart)
            .windowInsetsPadding(kobChromeInsets)
            .padding(horizontal = side, vertical = if (formFactor == FormFactor.Phone) 28.dp else 40.dp)
            .widthIn(max = 620.dp)
            .fillMaxWidth(),
        content = content,
    )
}
