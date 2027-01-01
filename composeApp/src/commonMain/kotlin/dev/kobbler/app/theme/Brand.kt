package dev.kobbler.app.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import dev.kobbler.app.resources.Res
import dev.kobbler.app.resources.inter_550
import dev.kobbler.app.resources.inter_650
import dev.kobbler.app.resources.inter_bold
import dev.kobbler.app.resources.inter_regular
import dev.kobbler.app.resources.inter_semibold
import dev.kobbler.app.resources.inter_tight_650
import dev.kobbler.app.resources.inter_tight_bold
import org.jetbrains.compose.resources.Font

/** What the web sets its buttons and headings in. */
internal val ButtonWeight = FontWeight(650)

/** The faces of kobbler's web page. The files hold Latin, Greek and Cyrillic; anything else falls back to the system's. */
@Composable
internal fun KobappTextStyles.inBrandFaces(): KobappTextStyles {
    val body = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_550, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
        Font(Res.font.inter_650, ButtonWeight),
        Font(Res.font.inter_bold, FontWeight.Bold),
    )
    val heading = FontFamily(Font(Res.font.inter_tight_650, ButtonWeight), Font(Res.font.inter_tight_bold, FontWeight.Bold))
    return remember(this, body, heading) { inFaces(body, heading) }
}

@Composable
internal fun wordmarkStyle(): TextStyle = KobappTheme.type.h3.copy(letterSpacing = (-0.02).em)

internal fun TextStyle.inMenuFace(): TextStyle = copy(fontWeight = FontWeight.Medium)
