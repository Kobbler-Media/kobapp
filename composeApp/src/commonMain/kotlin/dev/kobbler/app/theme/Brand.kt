package dev.kobbler.app.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import dev.kobbler.app.resources.Res
import dev.kobbler.app.resources.inter_550
import dev.kobbler.app.resources.inter_tight_bold
import org.jetbrains.compose.resources.Font

/** The faces of kobbler's web menu. The files hold Latin only; anything else falls back to the system's. */
@Composable
internal fun wordmarkStyle(): TextStyle = KobappTheme.type.h3.copy(
    fontFamily = FontFamily(Font(Res.font.inter_tight_bold, FontWeight.Bold)),
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.02).em,
)

@Composable
internal fun TextStyle.inMenuFace(): TextStyle = copy(
    fontFamily = FontFamily(Font(Res.font.inter_550, FontWeight.Medium)),
    fontWeight = FontWeight.Medium,
)
