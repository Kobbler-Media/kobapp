package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.ui.player.PlayOnButton
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.kobTopInset
import dev.kobbler.app.ui.rememberTopChromeShade
import dev.kobbler.app.ui.safeTopPadding

private val PhoneTopBarHeight = 48.dp

val phoneTopBarOverlap: Dp
    @Composable
    get() = kobTopInset + PhoneTopBarHeight

// The bar owns the top/side insets: it is the first thing the window paints, so
// nothing above it may reserve space or the whole screen shifts down. The page's picture
// runs up under it and the status bar, so it carries its own shade to keep both legible.
@Composable
fun KobPhoneTopBar(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val colors = KobappTheme.colors
    val shade = rememberTopChromeShade()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(shade)
            .safeTopPadding()
            .height(PhoneTopBarHeight)
            .padding(horizontal = 6.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = colors.textHi)
            }
        }
        Spacer(Modifier.weight(1f))
        PlayOnButton(tint = colors.textHi)
    }
}
