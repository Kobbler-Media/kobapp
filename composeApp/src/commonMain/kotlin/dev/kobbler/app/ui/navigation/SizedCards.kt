package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalKobappDimens

/**
 * Sizes [content]'s cards to the width it gets, less [rail], the menu it covers.
 * Measured, not BoxWithConstraints: subcomposition breaks focus traversal.
 */
@Composable
internal fun SizedCards(formFactor: FormFactor, modifier: Modifier = Modifier, rail: (Dp) -> Dp = { 0.dp }, content: @Composable () -> Unit) {
    val base = KobappTheme.dimens
    val density = LocalDensity.current
    var width by remember { mutableStateOf(0.dp) }
    val page = if (width > 0.dp) width - rail(width) else 0.dp
    val sized = remember(page, base, formFactor) {
        if (formFactor == FormFactor.Phone) phoneDimens(base, page) else wideDimens(base, page, tv = formFactor == FormFactor.TV)
    }
    Box(modifier.onSizeChanged { width = with(density) { it.width.toDp() } }) {
        CompositionLocalProvider(LocalKobappDimens provides sized, content = content)
    }
}
