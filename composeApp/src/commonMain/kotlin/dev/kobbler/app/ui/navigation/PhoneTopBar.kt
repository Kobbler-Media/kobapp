package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.ui.player.PlayOnButton
import dev.kobbler.app.ui.player.playOnOffered
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.kobTopInset
import dev.kobbler.app.ui.rememberTopChromeShade
import dev.kobbler.app.ui.safeTopPadding

private val PhoneTopBarHeight = 48.dp

val phoneTopBarOverlap: Dp
    @Composable
    get() = kobTopInset + PhoneTopBarHeight

/** How much of the bar stands over the page: a page with nothing to go back to starts at the status bar. */
@Composable
internal fun phoneTopBarHeight(back: Boolean): Dp = if (back) phoneTopBarOverlap else kobTopInset

/** Room at the end of a page's first line for what floats in its corner. */
val LocalPageCorner = compositionLocalOf { 0.dp }

@Composable
internal fun phonePageCorner(back: Boolean): Dp = if (!back && playOnOffered()) 48.dp else 0.dp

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
    if (onBack == null) {
        Box(modifier.fillMaxWidth()) {
            Spacer(Modifier.fillMaxWidth().background(shade).safeTopPadding())
            PlayOnButton(
                Modifier
                    .align(Alignment.TopEnd)
                    .safeTopPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .background(colors.bg.copy(alpha = 0.6f), CircleShape),
                tint = colors.textHi,
            )
        }
        return
    }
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
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = colors.textHi)
        }
        Spacer(Modifier.weight(1f))
        PlayOnButton(tint = colors.textHi)
    }
}
